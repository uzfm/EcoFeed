package eco;
import java.awt.*;
import java.awt.event.*;
import java.util.WeakHashMap;
import javax.swing.*;
import org.openpnp.gui.MainFrame;
import org.openpnp.gui.wizards.CameraConfigurationWizard;
import org.openpnp.model.*;
import org.openpnp.spi.*;
import org.openpnp.util.MovableUtils;
import org.openpnp.util.UiUtils;

/** Guard the top-camera 3D measurement workflow without changing OpenPnP's motion planner. */
final class CalibrationGuard {
 static final WeakHashMap<CameraConfigurationWizard,State> states=new WeakHashMap<>();
 static boolean installed;
 static void install(){
  if(installed)return;
  installed=true;
  Toolkit.getDefaultToolkit().addAWTEventListener(event->{
   Component c=null;
   if(event instanceof MouseEvent m&&m.getID()==MouseEvent.MOUSE_PRESSED)c=m.getComponent();
   if(event instanceof KeyEvent k&&k.getID()==KeyEvent.KEY_PRESSED)c=k.getComponent();
   if(event instanceof HierarchyEvent h&&(h.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0)c=h.getComponent();
   if(c==null||!c.isShowing())return;
   var wizard=c instanceof CameraConfigurationWizard w?w:
    (CameraConfigurationWizard)SwingUtilities.getAncestorOfClass(CameraConfigurationWizard.class,c);
   if(wizard!=null)try{attach(wizard);}catch(Exception ex){System.err.println("Camera guard: "+ex);}
  },AWTEvent.MOUSE_EVENT_MASK|AWTEvent.KEY_EVENT_MASK|AWTEvent.HIERARCHY_EVENT_MASK);
 }
 static Object get(Object w,String name)throws Exception{return CameraStatus.field(w,name);}
 static void set(Object w,String name,Object value)throws Exception{
  var f=CameraConfigurationWizard.class.getDeclaredField(name);f.setAccessible(true);f.set(w,value);
 }
 static Location secondTarget(Location anchor,Location nozzle)throws Exception{
  Location a=anchor.convertToUnits(nozzle.getUnits());
  if(Math.abs(nozzle.getZ()-a.getZ())<new Length(1,LengthUnit.Millimeters).convertToUnits(nozzle.getUnits()).getValue())
   throw new IllegalStateException("Для другого вимірювання змініть Z вибраного сопла щонайменше на 1 мм.");
  return a.derive(null,null,nozzle.getZ(),null);
 }
 static void attach(CameraConfigurationWizard w)throws Exception{
  if(states.containsKey(w))return;
  State s=new State(w);
  states.put(w,s);
  for(int i=1;i<=2;i++){
   JButton b=(JButton)get(w,"btnMeasure"+i);
   final int step=i;
   b.addPropertyChangeListener("action",e->{try{s.wrap(b,step);}catch(Exception ex){System.err.println(ex);}});
   s.wrap(b,i);
  }
 }
 static final class State{
  final CameraConfigurationWizard wizard;
  Location anchor, pendingLocation;
  Nozzle reference,pendingNozzle;
  boolean running;
  State(CameraConfigurationWizard wizard){this.wizard=wizard;}
  void wrap(JButton b,int step)throws Exception{
   Action nativeAction=b.getAction();
   if(nativeAction==null||nativeAction instanceof GuardAction)return;
   Action measure=(Action)get(wizard,"measure"+step+"Action");
   Action confirm=(Action)get(wizard,"confirmMeasure"+step+"Action");
   if(nativeAction!=measure&&nativeAction!=confirm)return;
   b.setAction(new GuardAction(this,step,nativeAction,nativeAction==confirm));
  }
  boolean top3d()throws Exception{
   return ((Camera)get(wizard,"camera")).getLooking()==Camera.Looking.Down&&
    ((JCheckBox)get(wizard,"enableUnitsPerPixel3D")).isSelected();
  }
  void action(int step,Action original,boolean confirm,ActionEvent event)throws Exception{
   Camera camera=(Camera)get(wizard,"camera");
   if(((JComboBox<?>)get(wizard,"lookingCb")).getSelectedItem()!=camera.getLooking())
    throw new IllegalStateException("Збережіть або перечитайте змінений напрямок камери перед вимірюванням.");
   if(!top3d()){original.actionPerformed(event);return;}
   if(running)throw new IllegalStateException("Вимірювання вже виконується.");
   if(confirm){
    if(MainFrame.get().getMachineControls().getSelectedNozzle()!=pendingNozzle)
     throw new IllegalStateException("Вибране сопло змінилося. Скасуйте вимірювання й повторіть його.");
    original.actionPerformed(event);
    if(step==1){anchor=pendingLocation;reference=pendingNozzle;}
    return;
   }
   var frame=MainFrame.get();var controls=frame.getMachineControls();
   var nozzle=controls.getSelectedNozzle();var selected=controls.getSelectedTool();
   var machine=Configuration.get().getMachine();
   if(!machine.isEnabled()||!machine.isHomed()||machine.isBusy()||ToolGuard.pending.get())
    throw new IllegalStateException("Потрібні увімкнений станок, Home та завершення попередньої команди.");
   if(nozzle==null||selected!=nozzle)
    throw new IllegalStateException("Спочатку виберіть потрібне сопло в керуванні станком.");
   Camera cam=(Camera)get(wizard,"camera");
   Location here=nozzle.getLocation();
   Location target=here;
   if(step==2){
    if(anchor==null||reference!=nozzle)
     throw new IllegalStateException("Повторіть перше вимірювання тим самим соплом.");
    target=secondTarget(anchor,here);
   }
   String text="Камера "+cam.getName()+", опорне сопло "+nozzle.getName()+".\n"+
    (step==1?"Ціль XY береться з поточної позиції сопла.":"Ціль XY залишається з першого вимірювання; Z береться з вибраного сопла.")+
    "\nПеревірте безпечний Z, зміщення та шлях головки. Підтвердити рух?";
   if(JOptionPane.showOptionDialog(wizard,text,"Перевірка вимірювання",JOptionPane.YES_NO_OPTION,
    JOptionPane.WARNING_MESSAGE,null,new String[]{"Рух","Скасувати"},"Скасувати")!=0)return;
   if(controls.getSelectedTool()!=nozzle||controls.getSelectedNozzle()!=nozzle)
    throw new IllegalStateException("Вибір сопла змінився. Повторіть вимірювання.");
   final Location location=target;
   running=true;
   JButton button=(JButton)get(wizard,"btnMeasure"+step);
   JButton other=(JButton)get(wizard,"btnMeasure"+(3-step));
   button.setEnabled(false);other.setEnabled(false);
   boolean[] success={false};
   try{
    ToolGuard.submit((UiUtils.Thrunnable)()->{
     MovableUtils.moveToLocationAtSafeZ(cam,location);
     MovableUtils.fireTargetedUserAction(cam);
     success[0]=true;
    },()->{
     running=false;
     try{
      if(success[0]){
       set(wizard,"measurementLocation",location);
       pendingLocation=location;pendingNozzle=nozzle;
       if(step==1){anchor=null;reference=null;}
       var view=frame.getCameraViews().ensureCameraVisible(cam);
       view.setSelectionEnabled(true);view.setSelection(0,0,100,100);
       button.setAction((Action)get(wizard,"confirmMeasure"+step+"Action"));
       ((Action)get(wizard,"cancelMeasure"+step+"Action")).setEnabled(true);
       ((Action)get(wizard,"measure"+(3-step)+"Action")).setEnabled(false);
      }else{button.setEnabled(true);other.setEnabled(true);}
     }catch(Exception ex){JOptionPane.showMessageDialog(wizard,ex.getMessage(),"Помилка вимірювання",JOptionPane.ERROR_MESSAGE);}
    });
   }catch(RuntimeException ex){running=false;button.setEnabled(true);other.setEnabled(true);throw ex;}
  }
 }
 static final class GuardAction extends AbstractAction{
  final State state;final int step;final Action original;final boolean confirm;
  GuardAction(State s,int i,Action a,boolean c){
   super((String)a.getValue(Action.NAME));state=s;step=i;original=a;confirm=c;
   setEnabled(a.isEnabled());a.addPropertyChangeListener(e->{if("enabled".equals(e.getPropertyName()))setEnabled(a.isEnabled());});
  }
  public void actionPerformed(ActionEvent e){
   try{state.action(step,original,confirm,e);}
   catch(Exception ex){JOptionPane.showMessageDialog(state.wizard,ex.getMessage(),"Перевірка вимірювання",JOptionPane.WARNING_MESSAGE);}
  }
 }
}
