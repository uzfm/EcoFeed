package eco;
import java.awt.*;
import java.util.*;
import javax.swing.*;
import javax.swing.event.*;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.model.*;
import static eco.EcoFeed.*;

/** EcoFeed templates are separate from OpenPnP's PushPull templates. */
final class EcoTemplates extends JPanel {
 final EcoFeed f;
 final AbstractConfigurationWizard wizard;
 final Dashboard dashboard;
 final JCheckBox template=new JCheckBox("Використовувати як шаблон?");
 final JCheckBox location=new JCheckBox("Копіювати координати?"),
  tape=new JCheckBox("Копіювати параметри стрічки?",true),vision=new JCheckBox("Копіювати параметри Vision?",true),
  motion=new JCheckBox("Рух EcoFeed",true),byPosition=new JCheckBox("Клонувати за XY камери");
 final JComboBox<EcoFeed> choices=new JComboBox<>();
 final JButton action=new JButton();
 final JLabel status=new JLabel();
 final Icon cloneIcon;
 boolean loading;
 String lastStatus="";

 static java.util.List<EcoFeed> marked(EcoFeed target){
  var result=new ArrayList<EcoFeed>();
  try{
   if(!Configuration.isInstanceInitialized()||Configuration.get().getMachine()==null)return result;
   for(var item:Configuration.get().getMachine().getFeeders()){
    if(!(item instanceof EcoFeed e)||e==target)continue;
    try{if(e.ecoTemplate())result.add(e);}catch(Exception ex){ex.printStackTrace();}
   }
  }catch(Exception ex){ex.printStackTrace();}
  return result;
 }
 static java.util.List<EcoFeed> sources(EcoFeed target,Part part){
  if(part==null||part.getPackage()==null)return java.util.List.of();
  return marked(target).stream().filter(e->e.getPart()!=null&&e.getPart().getPackage()!=null&&
   Objects.equals(e.getPart().getPackage().getId(),part.getPackage().getId())).toList();
 }
 EcoTemplates(EcoFeed f,AbstractConfigurationWizard wizard,Dashboard dashboard,Icon cloneIcon){
  super(new BorderLayout(0,5));this.f=f;this.wizard=wizard;this.dashboard=dashboard;this.cloneIcon=cloneIcon;
  JPanel grid=new JPanel(new GridLayout(0,2,5,3));
  grid.add(template);grid.add(byPosition);grid.add(location);grid.add(tape);grid.add(vision);grid.add(motion);
  grid.add(new JLabel("Шаблон EcoFeed"));grid.add(new JLabel("Джерело"));grid.add(choices);
  grid.add(action);grid.add(new JLabel());add(grid,BorderLayout.CENTER);
  add(status,BorderLayout.SOUTH);
  action.addActionListener(e->{if(template.isSelected())CloneFiles.run(this,()->{
   dashboard.saveUI();f.ecoTemplate(true);refresh();
   dashboard.message("Шаблон EcoFeed збережено • "+f.getName());
  });else apply(byPosition.isSelected());});
  choices.setRenderer(new DefaultListCellRenderer(){
   public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
    String text=value instanceof EcoFeed e?e.getName()+" ["+e.getId()+"]":"Немає активного шаблону";
    return super.getListCellRendererComponent(list,text,index,selected,focus);
   }
  });
  template.setToolTipText("Позначає цей EcoFeed як джерело для інших фідерів.");
  byPosition.setToolTipText("Переносить точки шаблону на поточний XY камери без руху станка.");
  try{template.setSelected(f.ecoTemplate());}catch(Exception ex){error(ex);}
  refresh();
  template.addActionListener(e->{if(loading)return;try{f.ecoTemplate(template.isSelected());refresh();}catch(Exception ex){template.setSelected(!template.isSelected());error(ex);}});
  choices.addPopupMenuListener(new PopupMenuListener(){
   public void popupMenuWillBecomeVisible(PopupMenuEvent e){refresh();}
   public void popupMenuWillBecomeInvisible(PopupMenuEvent e){}
   public void popupMenuCanceled(PopupMenuEvent e){}
  });
  addHierarchyListener(e->{if(isShowing())refresh();});
 }
 void error(Exception ex){JOptionPane.showMessageDialog(this,ex.getMessage(),"EcoFeed",JOptionPane.ERROR_MESSAGE);}
 void refresh(){
  if(loading)return;loading=true;
  try{
   Object previous=choices.getSelectedItem();var list=sources(f,f.getPart());
   choices.removeAllItems();for(var source:list)choices.addItem(source);
   if(previous!=null&&list.contains(previous))choices.setSelectedItem(previous);
   boolean asTemplate=template.isSelected(),available=!list.isEmpty()&&!asTemplate;
   action.setText(asTemplate?"Зберегти як шаблон":"Клонувати з шаблону");
   action.setIcon(asTemplate?new TemplateIcon():cloneIcon);
   action.setEnabled(asTemplate||available);
   choices.setEnabled(available);byPosition.setEnabled(available);
   for(var b:new JCheckBox[]{location,tape,vision,motion})b.setEnabled(!asTemplate);
   String reason;
   if(asTemplate)reason="Режим шаблону. Збережіть налаштування зеленою кнопкою.";
   else if(f.getPart()==null||f.getPart().getPackage()==null)reason="Клонування недоступне. Виберіть деталь із корпусом і збережіть форму.";
   else if(available)reason="Доступно шаблонів EcoFeed: "+list.size()+".";
   else if(marked(f).isEmpty())reason="Клонування недоступне. На іншому EcoFeed увімкніть «Використовувати як шаблон».";
   else reason="Клонування недоступне. Активні шаблони мають інший корпус.";
   status.setText("<html><body style='width:420px'>"+reason+"</body></html>");
   status.setForeground(asTemplate||available?new Color(0,105,84):new Color(153,65,12));
   status.setToolTipText(reason);action.setToolTipText(reason);choices.setToolTipText(reason);
   if(!reason.equals(lastStatus)){lastStatus=reason;dashboard.message("Шаблони • "+f.getName()+" ["+f.getId()+"] • "+reason);}
  }finally{loading=false;}
 }
 Map<String,Boolean> flags(){
  Map<String,Boolean> m=new HashMap<>();
  m.put("Clone Location Settings?",location.isSelected());m.put("Clone Tape Setting?",tape.isSelected());
  m.put("Clone Vision Settings?",vision.isSelected());m.put("Clone Push-Pull Settings?",motion.isSelected());return m;
 }
 void apply(boolean byPosition){
  try{
   var machine=Configuration.get().getMachine();
   require(!machine.isBusy(),"Машина зайнята");
   require(!f.ecoTemplate(),"Виберіть цільовий EcoFeed без прапорця шаблону");
   EcoFeed source=(EcoFeed)choices.getSelectedItem();
   require(source!=null&&sources(f,f.getPart()).contains(source),"Шаблон EcoFeed недоступний");
   var flags=flags();Location[] points=null;Location cameraBefore=null;
   if(byPosition){
    require(machine.isHomed(),"Спочатку Home");
    cameraBefore=mm(f.getCamera().getLocation());
    Location origin=mm(source.getLocation());
    double dx=cameraBefore.getX()-origin.getX(),dy=cameraBefore.getY()-origin.getY();
    require(Math.hypot(dx,dy)>0.01,"Наведіть камеру на нову деталь");
    Location[] old={source.getLocation(),source.getHole1Location(),source.getHole2Location(),
     source.getFeedStartLocation(),source.getFeedMid1Location(),source.getFeedMid2Location(),source.getFeedMid3Location(),source.getFeedEndLocation()};
    points=new Location[old.length];
    for(int i=0;i<old.length;i++){
     Location p=mm(old[i]);points[i]=p.isInitialized()?new Location(LengthUnit.Millimeters,p.getX()+dx,p.getY()+dy,p.getZ(),p.getRotation()):p;
    }
    flags.replaceAll((k,v)->true);
   }
   if(JOptionPane.showConfirmDialog(this,byPosition?"Перенести всі налаштування EcoFeed на XY камери? Руху не буде.":"Застосувати вибрані групи з шаблону EcoFeed?","EcoFeed",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
   require(!machine.isBusy()&&sources(f,f.getPart()).contains(source),"Стан змінився. Повторіть операцію");
   if(byPosition)require(cameraBefore.equals(mm(f.getCamera().getLocation())),"Камера перемістилася");
   transfer(source,flags,points);
   JOptionPane.showMessageDialog(this,"Шаблон застосовано. Перевірте координати й дозвіл подачі.","EcoFeed",JOptionPane.INFORMATION_MESSAGE);
  }catch(Exception ex){error(ex);}
 }
 void transfer(EcoFeed source,Map<String,Boolean> flags,Location[] points)throws Exception{
  Properties pending=dashboard.current();Object pendingTool=dashboard.motionTool.getSelectedItem();
  boolean toolChanged=dashboard.toolChosen;
  if(VisionLabels.hasEdits(wizard))CloneFiles.commit(wizard);
  CloneFiles.readInto(f,CloneFiles.data(source),flags);
  if(points!=null){
   f.setLocation(points[0]);f.setHole1Location(points[1]);f.setHole2Location(points[2]);
   f.setFeedStartLocation(points[3]);f.setFeedMid1Location(points[4]);f.setFeedMid2Location(points[5]);
   f.setFeedMid3Location(points[6]);f.setFeedEndLocation(points[7]);f.resetCalibration();
  }
  Configuration.get().save();
  VisionLabels.reloadWizard(wizard);
  var labels=VisionLabels.findLabels(wizard);if(labels!=null)labels.load();
  dashboard.afterClone(pending,pendingTool,toolChanged,flags);
 }
}
