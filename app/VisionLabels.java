package eco;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.event.*;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.model.*;
import org.openpnp.util.UiUtils;
import static eco.EcoFeed.*;

/** Simplifies the inherited Configuration/Vision panel for EcoFeed only. */
final class VisionLabels extends JPanel {
 final EcoFeed f;
 final AbstractConfigurationWizard wizard;
 final JTextField x=new JTextField(10),y=new JTextField(10);
 final JCheckBox beforeJob=new JCheckBox("Звіряти етикетку перед Job");
 final JLabel target=new JLabel();
 String oldX,oldY;boolean oldJob,loading;
 static void install(JPanel root,EcoFeed f,Dashboard dashboard){
  JPanel vision=findVision(root);AbstractConfigurationWizard wizard=findWizard(root);
  if(vision==null||wizard==null)return;
  if(vision.getClientProperty("eco.labels.installed")!=null)return;
  vision.putClientProperty("eco.labels.installed",Boolean.TRUE);
  var components=vision.getComponents();
  if(components.length==1&&components[0] instanceof JPanel form)components=form.getComponents();
  var rows=new LinkedHashMap<String,Component>();var buttons=new LinkedHashMap<String,AbstractButton>();
  for(int i=0;i<components.length;i++){
   Component c=components[i];
   if(c instanceof JLabel l&&i+1<components.length){
    String key=NativeText.canonical(l.getText(),"Calibration Trigger","Precision Average","Calibration Count","Precision wanted","Precision Confidence Limit","Vision Type");
    if(key!=null)rows.put(key,components[i+1]);
   }
   if(c instanceof AbstractButton b){
    String key=NativeText.canonical(b.getText(),"Reset Statistics","Edit Pipeline","Reset Pipeline","Setup OCR Region");
    if(key!=null)buttons.put(key,b);
   }
  }
  vision.removeAll();vision.setLayout(new BoxLayout(vision,BoxLayout.Y_AXIS));
  JPanel grid=new JPanel(new GridLayout(0,2,6,3));
  grid.setBorder(BorderFactory.createTitledBorder("Детекція перфорації"));
  Component type=rows.get("Vision Type");
  if(type instanceof JComponent selector){
   JLabel label=new JLabel("Метод пошуку отворів",new VisionIcons(VisionIcons.Kind.CAMERA),SwingConstants.LEFT);
   label.setLabelFor(selector);VisionHelp.attach(label,"Vision Type");VisionHelp.attach(selector,"Vision Type");
   VisionHelp.options(selector);grid.add(label);grid.add(selector);
  }
  grid.add(dashboard.fieldLabels[12]);grid.add(dashboard.inputs[12]);
  grid.add(dashboard.fieldLabels[21]);grid.add(dashboard.inputs[21]);
  JButton calibrate=new JButton("Калібрувати перфорацію",new VisionIcons(VisionIcons.Kind.TARGET));
  JLabel result=new JLabel("Очікування калібрування");
  calibrate.setToolTipText("Камера знаходить отвори й уточнює XY. Координати отворів задаються в «Конфігурація».");
  calibrate.addActionListener(e->{try{
   var machine=Configuration.get().getMachine();
   require(machine.isEnabled()&&machine.isHomed(),"Увімкніть станок і виконайте Home");
   require(!VisionLabels.hasEdits(wizard),"Спочатку збережіть метод пошуку");
   require(Math.abs(num(dashboard.current(),"maxShift")-num(f.settings(),"maxShift"))<0.000001,"Спочатку збережіть максимальну поправку");
   calibrate.setEnabled(false);result.setText("Пошук отворів…");
   ToolGuard.submit((UiUtils.Thrunnable)()->{
    try{
     var camera=f.getCamera();
     var target=f.getNominalVisionLocation();
     org.openpnp.util.MovableUtils.moveToLocationAtSafeZ(camera,target);
     f.setCalibrationTrigger(org.openpnp.machine.reference.feeder.ReferencePushPullFeeder.CalibrationTrigger.OnEachTapeFeed);
     f.resetCalibration();f.assertCalibrated(true);
     String text="Калібрування завершено • "+fmt(f.getVisionOffset());
     SwingUtilities.invokeLater(()->{result.setText(text);dashboard.message(text);});
    }catch(Exception ex){f.resetCalibration();throw ex;}
   },()->calibrate.setEnabled(true),error->{
    String text="Калібрування не виконано • "+error.getMessage();
    SwingUtilities.invokeLater(()->{result.setText(text);dashboard.message(text);});
   });
  }catch(Exception ex){calibrate.setEnabled(true);result.setText(ex.getMessage());dashboard.message(ex.getMessage());}});
  grid.add(calibrate);grid.add(result);
  vision.add(grid);
  VisionLabels labels=new VisionLabels(f,wizard,buttons.get("Setup OCR Region"));vision.add(labels);
  wizard.putClientProperty("eco.vision.labels",labels);
  AbstractButton apply=wizardButton(wizard,"btnApply"),reset=wizardButton(wizard,"btnReset");
  if(apply!=null){
   ActionListener[] original=apply.getActionListeners();for(var l:original)apply.removeActionListener(l);
   apply.addActionListener(e->{try{
    boolean changed=labels.changed();
    if(changed)labels.validateFields();
    wizard.validateInput();
    var save=AbstractConfigurationWizard.class.getDeclaredMethod("saveToModel");save.setAccessible(true);save.invoke(wizard);
    for(var l:original)l.actionPerformed(e);
    if(changed)labels.persist();
    Configuration.get().save();labels.load();
   }catch(Exception ex){labels.error(ex);}});
  }
  if(reset!=null)reset.addActionListener(e->SwingUtilities.invokeLater(labels::load));
  vision.revalidate();vision.repaint();
 }
 static AbstractButton wizardButton(AbstractConfigurationWizard wizard,String field){
  try{var f=AbstractConfigurationWizard.class.getDeclaredField(field);f.setAccessible(true);return (AbstractButton)f.get(wizard);}
  catch(Exception ex){return null;}
 }
 // OpenPnP's isDirty() may be true before any edit. Reset is enabled
 // only after the wizard has received a change notification.
 static boolean hasEdits(AbstractConfigurationWizard wizard){
  AbstractButton reset=wizardButton(wizard,"btnReset");
  return reset!=null&&reset.isEnabled();
 }
 static void reloadWizard(AbstractConfigurationWizard wizard)throws Exception{
  AbstractButton reset=wizardButton(wizard,"btnReset");
  if(reset!=null&&reset.isEnabled()){reset.doClick();return;}
  var reload=AbstractConfigurationWizard.class.getDeclaredMethod("loadFromModel");
  reload.setAccessible(true);reload.invoke(wizard);
 }
 static JPanel findVision(Component c){
  if(c instanceof JPanel p&&p.getBorder() instanceof TitledBorder b&&NativeText.matches(b.getTitle(),"Vision"))return p;
  if(c instanceof Container z)for(var child:z.getComponents()){var p=findVision(child);if(p!=null)return p;}return null;
 }
 static AbstractConfigurationWizard findWizard(Component c){
  if(c instanceof AbstractConfigurationWizard w)return w;
  if(c instanceof Container z)for(var child:z.getComponents()){var w=findWizard(child);if(w!=null)return w;}return null;
 }
 static VisionLabels findLabels(Component c){
  if(c instanceof VisionLabels v)return v;
  if(c instanceof JComponent j&&j.getClientProperty("eco.vision.labels") instanceof VisionLabels v)return v;
  if(c instanceof Container z)for(var child:z.getComponents()){var v=findLabels(child);if(v!=null)return v;}return null;
 }
 static AbstractButton findButton(Component c,String text){
  if(c instanceof AbstractButton b&&NativeText.matches(b.getText(),text))return b;
  if(c instanceof Container z)for(var child:z.getComponents()){var b=findButton(child,text);if(b!=null)return b;}return null;
 }
 VisionLabels(EcoFeed f,AbstractConfigurationWizard wizard,AbstractButton setup){
  super(new GridLayout(0,2,6,3));this.f=f;this.wizard=wizard;
  setBorder(BorderFactory.createTitledBorder("Етикетка OCR"));
  JLabel lx=new JLabel("ΔX від середини отворів, мм",new VisionIcons(VisionIcons.Kind.X),SwingConstants.LEFT);
  JLabel ly=new JLabel("ΔY від середини отворів, мм",new VisionIcons(VisionIcons.Kind.Y),SwingConstants.LEFT);
  JLabel lt=new JLabel("Ціль камери",new VisionIcons(VisionIcons.Kind.TARGET),SwingConstants.LEFT);
  lx.setLabelFor(x);ly.setLabelFor(y);
  VisionHelp.attach(lx,"dx");VisionHelp.attach(x,"dx");VisionHelp.attach(ly,"dy");VisionHelp.attach(y,"dy");
  VisionHelp.attach(lt,"target");VisionHelp.attach(target,"target");VisionHelp.attach(beforeJob,"job");
  add(lx);add(x);add(ly);add(y);add(lt);add(target);add(beforeJob);
  if(setup!=null){setup.setText("Налаштувати область");VisionIcons.icon(setup,VisionIcons.Kind.ROI);VisionHelp.attach(setup,"roi");add(setup);}else add(new JLabel());
  JButton capture=new JButton("Записати з камери"),read=new JButton("OCR етикетки • РУХ");add(capture);add(read);
  JButton current=new JButton("OCR поточного кадру");add(current);add(new JLabel("Без руху"));
  VisionIcons.icon(capture,VisionIcons.Kind.CAPTURE);VisionIcons.icon(read,VisionIcons.Kind.OCR);
  VisionIcons.icon(current,VisionIcons.Kind.FRAME);
  VisionHelp.attach(capture,"capture");VisionHelp.attach(read,"read");VisionHelp.attach(current,"current");
  current.addActionListener(e->{try{ToolGuard.submit((UiUtils.Thrunnable)()->{
   String result=f.ocr(false);SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(this,VisionHelp.ocrText(result),"Розпізнавання етикетки",JOptionPane.INFORMATION_MESSAGE));
  });}catch(Exception ex){error(ex);}});
  load();
  capture.addActionListener(e->{try{
   var m=Configuration.get().getMachine();require(m.isHomed()&&!m.isBusy(),"Потрібні Home та вільний станок");
   Location d=mm(f.getCamera().getLocation()).subtract(mm(f.getNominalVisionLocation()));
   x.setText(Double.toString(d.getX()));y.setText(Double.toString(d.getY()));
  }catch(Exception ex){error(ex);}});
  read.addActionListener(e->{try{
   var m=Configuration.get().getMachine();require(m.isEnabled()&&m.isHomed()&&!m.isBusy(),"Потрібні увімкнення, Home та вільний станок");
   require(!changed(),"Спочатку натисніть Apply / Зберегти");
   ToolGuard.submit((UiUtils.Thrunnable)()->{String result=f.ocr(true);SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(this,VisionHelp.ocrText(result),"Розпізнавання етикетки",JOptionPane.INFORMATION_MESSAGE));});
  }catch(Exception ex){error(ex);}});
  DocumentListener listener=new DocumentListener(){public void insertUpdate(DocumentEvent e){edited();}public void removeUpdate(DocumentEvent e){edited();}public void changedUpdate(DocumentEvent e){edited();}};
  x.getDocument().addDocumentListener(listener);y.getDocument().addDocumentListener(listener);beforeJob.addItemListener(e->edited());
 }
 void load(){
  loading=true;
  try{
   var r=f.getOcrRegion();Location v=r==null?null:r.getOffsets();if(v!=null)v=mm(v);
   oldX=v==null?"":Double.toString(v.getX());oldY=v==null?"":Double.toString(v.getY());
   oldJob=on(f.settings(),"ocr");x.setText(oldX);y.setText(oldY);beforeJob.setSelected(oldJob);preview();
  }catch(Exception ex){target.setText("Немає налаштувань");}finally{loading=false;}
 }
 double number(JTextField t)throws Exception{Properties p=new Properties();p.setProperty("v",t.getText().trim());return num(p,"v");}
 void preview(){try{Location b=mm(f.getNominalVisionLocation());target.setText(String.format(Locale.US,"X %.3f  Y %.3f",b.getX()+number(x),b.getY()+number(y)));}catch(Exception ex){target.setText("Задайте ΔX/ΔY");}}
 boolean changed(){return !Objects.equals(oldX,x.getText())||!Objects.equals(oldY,y.getText())||oldJob!=beforeJob.isSelected();}
 void edited(){
  preview();if(loading||!changed())return;
  try{var m=AbstractConfigurationWizard.class.getDeclaredMethod("notifyChange");m.setAccessible(true);m.invoke(wizard);}catch(Exception ex){error(ex);}
 }
 void validateFields()throws Exception{
  if(!Objects.equals(oldX,x.getText())||!Objects.equals(oldY,y.getText())){
   number(x);number(y);require(f.getOcrRegion()!=null,"Спочатку налаштуйте область етикетки");
  }
  if(beforeJob.isSelected())require(f.getOcrRegion()!=null,"Спочатку налаштуйте область етикетки");
 }
 void persist()throws Exception{
  if(!Objects.equals(oldX,x.getText())||!Objects.equals(oldY,y.getText())){
   var r=f.getOcrRegion();Location v=r.getOffsets()==null?xyz(0,0,0):mm(r.getOffsets());
   f.setOcrRegion(new RegionOfInterest(r.getUpperLeftCorner(),r.getUpperRightCorner(),r.getLowerLeftCorner(),r.isRectify(),v.derive(number(x),number(y),null,null)));
  }
  if(oldJob!=beforeJob.isSelected()){Properties p=f.settings();p.setProperty("ocr",Boolean.toString(beforeJob.isSelected()));f.store(p);}
 }
 void error(Exception ex){
  if(GraphicsEnvironment.isHeadless())throw new IllegalStateException(ex);
  JOptionPane.showMessageDialog(this,ex.getMessage(),"Помилка Vision",JOptionPane.ERROR_MESSAGE);
 }
}
