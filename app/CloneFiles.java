package eco;

import java.awt.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import com.jgoodies.forms.layout.*;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.model.*;
import org.openpnp.spi.Actuator;
import static eco.EcoFeed.*;

final class CloneFiles {
 static JPanel find(Component c){
  if(c instanceof JPanel p&&p.getBorder() instanceof TitledBorder b&&NativeText.matches(b.getTitle(),"Clone Settings"))return p;
  if(c instanceof Container z)for(var child:z.getComponents()){var p=find(child);if(p!=null)return p;}return null;
 }
 static void install(JPanel root,EcoFeed f,Dashboard dashboard){
  JPanel panel=find(root);var wizard=VisionLabels.findWizard(root);
  if(panel==null||wizard==null||panel.getClientProperty("eco.clone.files")!=null)return;
  if(!(panel.getLayout() instanceof FormLayout layout))return;
  AbstractButton nativeClone=VisionLabels.findButton(panel,"Clone from Template");
  Icon cloneIcon=nativeClone==null?null:nativeClone.getIcon();
  panel.putClientProperty("eco.clone.files",Boolean.TRUE);
  panel.removeAll();panel.setLayout(new BorderLayout(0,5));
  panel.add(new EcoTemplates(f,wizard,dashboard,cloneIcon),BorderLayout.CENTER);
  JPanel actions=new JPanel(new GridLayout(1,2,5,0));
  JButton save=new JButton("Зберегти у файл"),open=new JButton("Відкрити файл");
  save.setIcon(new TemplateIcon());open.setIcon(cloneIcon);
  actions.add(save);actions.add(open);
  save.setToolTipText("Записує шаблон EcoFeed з геометрією, Vision і рухом у .eco.");
  open.setToolTipText("Застосовує файл за вибраними прапорцями Clone Settings.");
  save.addActionListener(e->run(panel,()->file(panel,wizard,f,true)));
  open.addActionListener(e->run(panel,()->file(panel,wizard,f,false)));
  panel.add(actions,BorderLayout.SOUTH);
  panel.revalidate();panel.repaint();
 }
 interface Work{void run()throws Exception;}
 static void run(Component parent,Work w){try{
  require(!Configuration.get().getMachine().isBusy(),"Машина зайнята");w.run();
 }catch(Exception ex){JOptionPane.showMessageDialog(parent,ex.getMessage(),"EcoFeed",JOptionPane.ERROR_MESSAGE);}}
 static Map<String,Boolean> flags(JPanel panel){
  for(Component c:panel.getComponents())if(c instanceof EcoTemplates t)return t.flags();
  Map<String,Boolean> result=new HashMap<>();Component[] a=panel.getComponents();
  for(int i=0;i<a.length-1;i++)if(a[i] instanceof JLabel l&&a[i+1] instanceof JCheckBox b)result.put(l.getText(),b.isSelected());
  return result;
 }
 static boolean flag(Map<String,Boolean> m,String key){return Boolean.TRUE.equals(m.get(key));}
 static Set<String> selectedKeys(Map<String,Boolean> flags){
  Set<String> selected=new HashSet<>();
  if(flag(flags,"Clone Tape Setting?"))selected.add("distance");
  if(flag(flags,"Clone Push-Pull Settings?"))Collections.addAll(selected,"feedZ","direction","hole","speed","useN1","strokeTrim");
  if(flag(flags,"Clone Vision Settings?"))Collections.addAll(selected,"roiX","roiY","confidence","limit","maxShift","interval","check","auto","after","post","ocr","strokeLimit");
  return selected;
 }
 static void commit(AbstractConfigurationWizard wizard)throws Exception{
  wizard.validateInput();var save=AbstractConfigurationWizard.class.getDeclaredMethod("saveToModel");save.setAccessible(true);save.invoke(wizard);
  var labels=VisionLabels.findLabels(wizard);
  if(labels!=null&&labels.changed()){labels.validateFields();labels.persist();labels.load();}
 }
 static JFileChooser chooser(){
  JFileChooser c=new JFileChooser(root().resolve("templates").toFile());c.setFileFilter(new FileNameExtensionFilter("EcoFeed (*.eco)","eco"));return c;
 }
 static void file(JPanel panel,AbstractConfigurationWizard wizard,EcoFeed f,boolean export)throws Exception{
  Files.createDirectories(root().resolve("templates"));JFileChooser c=chooser();
  if((export?c.showSaveDialog(panel):c.showOpenDialog(panel))!=JFileChooser.APPROVE_OPTION)return;
  Path path=c.getSelectedFile().toPath();
  if(export){
   if(!path.toString().toLowerCase(Locale.ROOT).endsWith(".eco"))path=Path.of(path+".eco");
   if(Files.exists(path)&&JOptionPane.showConfirmDialog(panel,"Замінити файл?","EcoFeed",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
   commit(wizard);write(path,f);
   JOptionPane.showMessageDialog(panel,"Шаблон збережено: "+path,"EcoFeed",JOptionPane.INFORMATION_MESSAGE);
  }else{
   Properties data=load(path);var flags=flags(panel);
   String msg="Застосувати вибрані групи Clone Settings з файлу?\nПеревірте координати й привід перед подачею. Дозвіл подачі буде вимкнено.";
   if(JOptionPane.showConfirmDialog(panel,msg,"EcoFeed",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
   commit(wizard);readInto(f,data,flags);
   Configuration.get().save();
   VisionLabels.reloadWizard(wizard);
   var labels=VisionLabels.findLabels(wizard);if(labels!=null)labels.load();
   Component top=SwingUtilities.getAncestorOfClass(JTabbedPane.class,wizard);refresh(top,f);
   JOptionPane.showMessageDialog(panel,"Шаблон застосовано. Перевірте координати перед роботою.","EcoFeed",JOptionPane.INFORMATION_MESSAGE);
  }
 }
 static void refresh(Component c,EcoFeed f)throws Exception{
  if(c instanceof Dashboard d&&d.f==f){d.set(f.settings());return;}
  if(c instanceof Dashboard.Sheet s&&s.owner().f==f){s.owner().set(f.settings());return;}
  if(c instanceof Container z)for(var child:z.getComponents())refresh(child,f);
 }
 static void write(Path path,EcoFeed f)throws Exception{
  save(path,data(f));
 }
 static Properties data(EcoFeed f)throws Exception{
  Properties out=new Properties(),p=f.settings();out.setProperty("format","EcoFeed-2");
  StringWriter xml=new StringWriter();Configuration.createSerializer().write(f,xml);out.setProperty("feederXml",xml.toString());
  if(f.getActuator()!=null)out.setProperty("actuator",f.getActuator().getName());
  if(f.getActuator2()!=null)out.setProperty("actuator2",f.getActuator2().getName());
  for(String k:KEYS)if(k!=null&&!GLOBAL.contains(k)&&!k.equals("armed"))out.setProperty("eco."+k,p.getProperty(k));
  return out;
 }
 static Actuator actuator(String name)throws Exception{
  if(name==null||name.isBlank())return null;
  var m=Configuration.get().getMachine();var matches=new LinkedHashSet<Actuator>();
  for(var a:m.getActuators())if(name.equals(a.getName()))matches.add(a);
  for(var h:m.getHeads())for(var a:h.getActuators())if(name.equals(a.getName()))matches.add(a);
  require(matches.size()==1,"Не знайдено однозначний актуатор: "+name);return matches.iterator().next();
 }
 static Location relocate(Location point,Location from,Location to){
  point=mm(point);from=mm(from);to=mm(to);
  double angle=to.getRotation()-from.getRotation(),r=Math.toRadians(angle);
  double x=point.getX()-from.getX(),y=point.getY()-from.getY();
  return new Location(LengthUnit.Millimeters,to.getX()+x*Math.cos(r)-y*Math.sin(r),to.getY()+x*Math.sin(r)+y*Math.cos(r),
   to.getZ()+point.getZ()-from.getZ(),point.getRotation()+angle);
 }
 static void readInto(EcoFeed target,Properties data,Map<String,Boolean> flags)throws Exception{
  String format=data.getProperty("format");require("EcoFeed-1".equals(format)||"EcoFeed-2".equals(format),"Невідомий формат шаблону");
  boolean location=flag(flags,"Clone Location Settings?"),tape=flag(flags,"Clone Tape Setting?"),
   vision=flag(flags,"Clone Vision Settings?"),push=flag(flags,"Clone Push-Pull Settings?");
  require(location||tape||vision||push,"Виберіть групи Clone Settings");
  Properties p=target.settings();EcoFeed source=null;
  if("EcoFeed-2".equals(format)){
   String xml=data.getProperty("feederXml","");require(!xml.isBlank()&&xml.length()<8_000_000&&!xml.contains("<!DOCTYPE")&&!xml.contains("<!ENTITY"),"Некоректний шаблон");
   source=Configuration.createSerializer().read(EcoFeed.class,xml);
   source.setPart(target.getPart());
   if(push){source.setActuator(actuator(data.getProperty("actuator")));source.setActuator2(actuator(data.getProperty("actuator2")));}
  }
  Set<String> selected=selectedKeys(flags);
  for(String k:selected){String v=data.getProperty("eco."+k,"EcoFeed-1".equals(format)?data.getProperty(k):null);if(v!=null)p.setProperty(k,v);}
  if(push&&"EcoFeed-1".equals(format)&&data.getProperty("feedZ")==null&&data.getProperty("surface")!=null&&data.getProperty("depth")!=null)
   p.setProperty("feedZ",Double.toString(num(data,"surface")-num(data,"depth")));
  if(source!=null){
   Location oldLocation=target.getLocation();
   RegionOfInterest oldOcr=target.getOcrRegion();
   Location[] oldPath={target.getFeedStartLocation(),target.getFeedMid1Location(),target.getFeedMid2Location(),target.getFeedMid3Location(),target.getFeedEndLocation()};
   if(location){target.setLocation(source.getLocation());target.setHole1Location(source.getHole1Location());target.setHole2Location(source.getHole2Location());}
   if(push&&!location&&data.getProperty("eco.feedZ")!=null){
    double dz=mm(target.getLocation()).getZ()-mm(source.getLocation()).getZ();p.setProperty("feedZ",Double.toString(num(p,"feedZ")+dz));
   }
   target.cloneFeederSettings(location,tape,push,vision,true,source);
   RegionOfInterest ocr=vision?source.getOcrRegion():oldOcr;
   target.setOcrRegion(ocr==null?null:ocr.rotateXy(0));
   // The native clone routine also translates motion points. Preserve the
   // destination's motion when that group was not selected.
   if(!push){
    if(location)for(int i=0;i<oldPath.length;i++)oldPath[i]=relocate(oldPath[i],oldLocation,target.getLocation());
    target.setFeedStartLocation(oldPath[0]);target.setFeedMid1Location(oldPath[1]);target.setFeedMid2Location(oldPath[2]);
    target.setFeedMid3Location(oldPath[3]);target.setFeedEndLocation(oldPath[4]);
   }
  }
  p.setProperty("armed","false");target.store(p);target.resetCalibration();
 }
}
