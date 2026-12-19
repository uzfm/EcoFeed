package eco;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.openpnp.model.*;
import org.openpnp.util.UiUtils;
import static eco.EcoFeed.*;

/** Label checks for EcoFeed only. A recognized ID is never assigned without confirmation. */
final class LabelReview {
 record Target(EcoFeed feeder,Part original,Location location){}
 record Reading(Target target,Part recognized,String text,String failure){}

 static String recognizedId(String output){
  if(output==null||output.contains("Перевірте символи"))return null;
  return output.lines().filter(s->s.startsWith("Part ID    "))
   .map(s->s.substring(11).trim()).filter(s->!s.isEmpty()&&!s.equals("немає однозначного збігу"))
   .findFirst().orElse(null);
 }
 static Target target(EcoFeed feeder)throws Exception{
  var region=feeder.getOcrRegion();
  require(region!=null&&region.getOffsets()!=null,"Не налаштовано область етикетки OCR");
  Location location=feeder.getOcrLocation();
  require(location!=null&&location.isInitialized(),"Не задано координати етикетки");
  return new Target(feeder,feeder.getPart(),location);
 }
 static boolean unchanged(Target t){
  try{return Configuration.get().getMachine().getFeeders().contains(t.feeder())
   &&t.feeder().getPart()==t.original()&&Objects.equals(t.location(),t.feeder().getOcrLocation());}
  catch(Exception ex){return false;}
 }
 static JPanel panel(EcoFeed feeder){
  JPanel p=new JPanel(new GridLayout(0,2,6,4));
  p.setBorder(BorderFactory.createTitledBorder("Перевірка етикеток EcoFeed"));
  JButton one=new JButton("Перевірити етикетку OCR • РУХ",new VisionIcons(VisionIcons.Kind.OCR));
  JButton all=new JButton("Перевірити всі EcoFeed • РУХ",new VisionIcons(VisionIcons.Kind.FRAME));
  one.setToolTipText("Камера прочитає етикетку цього EcoFeed і звірить ID деталі.");
  all.setToolTipText("Камера послідовно перевірить етикетки всіх EcoFeed із налаштованим OCR.");
  one.addActionListener(e->start(p,feeder,false));
  all.addActionListener(e->start(p,feeder,true));
  p.add(one);p.add(all);return p;
 }
 static void start(Component parent,EcoFeed feeder,boolean all){
  try{
   var machine=Configuration.get().getMachine();
   require(machine.isEnabled()&&machine.isHomed()&&!machine.isBusy(),"Потрібні увімкнений станок, Home і вільна машина");
   var targets=new ArrayList<Target>();var skipped=new ArrayList<String>();
   if(all){
    for(var f:machine.getFeeders())if(f instanceof EcoFeed eco){
     try{targets.add(target(eco));}catch(Exception ex){skipped.add(eco.getName()+" • "+ex.getMessage());}
    }
   }else targets.add(target(feeder));
   require(!targets.isEmpty(),"Немає налаштованих етикеток EcoFeed. "+String.join("\n",skipped));
   if(all){
    String names=String.join("\n",targets.stream().map(t->t.feeder().getName()).toList());
    String text="Камера переміститься до етикеток на безпечній висоті. Перевірте вільний шлях.\n\n"+names;
    if(!skipped.isEmpty())text+="\n\nПропущено без OCR\n"+String.join("\n",skipped);
    JTextArea area=new JTextArea(text,Math.min(18,Math.max(5,targets.size()+skipped.size()+4)),48);
    area.setEditable(false);area.setCaretPosition(0);
    if(JOptionPane.showConfirmDialog(parent,new JScrollPane(area),"Перевірити всі EcoFeed",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
   }
   var result=new AtomicReference<List<Reading>>();
   ToolGuard.submit((UiUtils.Thrunnable)()->{
    var readings=new ArrayList<Reading>();
    for(int index=0;index<targets.size();index++){
     Target t=targets.get(index);
     try{
      require(machine.isEnabled()&&machine.isHomed()&&unchanged(t),"Стан фідера змінився");
      String text=t.feeder().ocr(true);
      require(unchanged(t),"Параметри змінилися під час OCR");
      String id=recognizedId(text);
      Part part=id==null?null:Configuration.get().getPart(id);
      if(part!=null&&!id.equals(part.getId()))part=null;
      readings.add(new Reading(t,part,text,part==null?"Немає однозначного ID":null));
     }catch(Exception ex){
      readings.add(new Reading(t,null,"",ex.getMessage()));
      for(int j=index+1;j<targets.size();j++)
       skipped.add(targets.get(j).feeder().getName()+" • не перевірено після помилки");
      break;
     }
    }
    result.set(readings);
   },()->{
    List<Reading> readings=result.get();
    if(readings!=null)SwingUtilities.invokeLater(()->review(parent,readings,skipped));
   },error->JOptionPane.showMessageDialog(parent,error.getMessage(),"Перевірка OCR",JOptionPane.ERROR_MESSAGE));
  }catch(Exception ex){JOptionPane.showMessageDialog(parent,ex.getMessage(),"Перевірка OCR",JOptionPane.WARNING_MESSAGE);}
 }
 static String id(Part p){return p==null?"—":p.getId();}
 static void review(Component parent,List<Reading> readings,List<String> skipped){
  var summary=new StringBuilder();
  for(Reading r:readings){
   Target t=r.target();
   if(r.failure()!=null){summary.append(t.feeder().getName()).append(" • ").append(r.failure()).append("\n");continue;}
   if(Objects.equals(id(t.original()),id(r.recognized()))){
    summary.append(t.feeder().getName()).append(" • збігається\n");continue;
   }
   String msg="Фідер  "+t.feeder().getName()+"\nПризначено  "+id(t.original())+
    "\nНа етикетці  "+id(r.recognized())+"\n\nЗамінити деталь у фідері?";
   JPanel detail=new JPanel(new BorderLayout(0,6));
   detail.add(new JLabel("<html>"+msg.replace("&","&amp;").replace("<","&lt;").replace("\n","<br>")+"</html>"),BorderLayout.NORTH);
   try{
    var preview=t.feeder().sample("label").resolveSibling("label.png.preview.png");
    if(java.nio.file.Files.isRegularFile(preview)){
     var image=javax.imageio.ImageIO.read(preview.toFile());
     if(image!=null)detail.add(new JLabel(new ImageIcon(image)),BorderLayout.CENTER);
    }
   }catch(Exception ignored){}
   int choice=JOptionPane.showOptionDialog(parent,detail,"Розбіжність OCR",JOptionPane.DEFAULT_OPTION,
    JOptionPane.QUESTION_MESSAGE,null,new String[]{"Замінити деталь","Пропустити","Завершити"},"Пропустити");
   if(choice==2||choice==JOptionPane.CLOSED_OPTION)break;
   if(choice!=0){summary.append(t.feeder().getName()).append(" • залишено без змін\n");continue;}
   try{
    var machine=Configuration.get().getMachine();
    require(!machine.isBusy()&&unchanged(t),"Фідер змінився або станок зайнятий. Повторіть перевірку.");
    t.feeder().setPart(r.recognized());
    try{Configuration.get().save();}catch(Exception ex){t.feeder().setPart(t.original());throw ex;}
    summary.append(t.feeder().getName()).append(" • призначено ").append(id(r.recognized())).append("\n");
   }catch(Exception ex){summary.append(t.feeder().getName()).append(" • ").append(ex.getMessage()).append("\n");}
  }
  for(String s:skipped)summary.append(s).append("\n");
  JTextArea area=new JTextArea(summary.toString(),Math.min(16,Math.max(4,readings.size()+skipped.size())),48);
  area.setEditable(false);area.setCaretPosition(0);
  JOptionPane.showMessageDialog(parent,new JScrollPane(area),"Результат перевірки OCR",JOptionPane.INFORMATION_MESSAGE);
 }
}
