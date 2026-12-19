package eco;

import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import org.openpnp.machine.reference.ReferenceNozzle;
import org.openpnp.machine.reference.ReferenceNozzleTip;
import org.openpnp.model.Configuration;
import org.openpnp.spi.Nozzle;
import org.openpnp.spi.Actuator;
import org.openpnp.util.UiUtils;

/** Manual vacuum diagnostics. All controller I/O runs on the machine task queue. */
final class VacuumPanel extends JPanel {
 private static final AtomicBoolean active=new AtomicBoolean();
 private final Dashboard dashboard;
 private final JComboBox<Nozzle> nozzles=new JComboBox<>();
 private final JLabel reading=new JLabel("—",SwingConstants.CENTER);
 private final JLabel status=new JLabel("Виберіть сопло.");
 private final JTextField onLow=new JTextField(8),onHigh=new JTextField(8),
  offLow=new JTextField(8),offHigh=new JTextField(8);
 private final JCheckBox afterPick=new JCheckBox("Перевіряти утримання після забору");
 private final JButton start=new JButton("Увімкнути насос і клапан"),
  stop=new JButton("Вимкнути вакуум"),read=new JButton("Зчитати"),
  save=new JButton("Зберегти в наконечник");
 private volatile boolean stopping;
 private boolean running;

 VacuumPanel(Dashboard dashboard){
  super(new BorderLayout(6,8));this.dashboard=dashboard;
  setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
  JPanel body=new JPanel();body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));add(body,BorderLayout.NORTH);
  JPanel selection=new JPanel(new FlowLayout(FlowLayout.LEFT));selection.add(new JLabel("Сопло"));selection.add(nozzles);
  body.add(selection);
  var machine=Configuration.get().getMachine();
  if(machine!=null)for(var head:machine.getHeads())for(var n:head.getNozzles())nozzles.addItem(n);
  nozzles.setRenderer(new DefaultListCellRenderer(){
   @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
    return super.getListCellRendererComponent(list,value instanceof Nozzle n?n.getName():value,index,selected,focus);
   }
  });
  reading.setFont(new Font("Segoe UI",Font.BOLD,32));reading.setForeground(new Color(0,105,84));
  JPanel meter=new JPanel(new BorderLayout());meter.setBorder(BorderFactory.createTitledBorder("Показ датчика вакууму"));
  meter.add(reading);body.add(meter);
  JPanel controls=new JPanel(new FlowLayout(FlowLayout.LEFT));controls.add(start);controls.add(stop);controls.add(read);body.add(controls);
  stop.setEnabled(false);
  start.setToolTipText("Вмикає насос головки та клапан вибраного сопла. Без руху осей. Автовимкнення через 120 с.");
  stop.setToolTipText("Вимикає клапан і насос після завершення поточного читання.");
  read.setToolTipText("Зчитує значення датчика без увімкнення насоса чи клапана.");
  JPanel limits=new JPanel(new GridLayout(0,2,6,4));limits.setBorder(BorderFactory.createTitledBorder("Межі встановленого наконечника"));
  limits.add(new JLabel("Part On • мінімум"));limits.add(onLow);
  limits.add(new JLabel("Part On • максимум"));limits.add(onHigh);
  limits.add(new JLabel("Part Off • мінімум"));limits.add(offLow);
  limits.add(new JLabel("Part Off • максимум"));limits.add(offHigh);
  limits.add(afterPick);limits.add(save);body.add(limits);
  body.add(new JLabel("Показ в одиницях контролера. Збереження меж установлює метод Absolute."));
  body.add(status);
  nozzles.addActionListener(e->loadTip());start.addActionListener(e->begin());
  stop.addActionListener(e->{stopping=true;status.setText("Вимкнення…");});
  read.addActionListener(e->readOnce());save.addActionListener(e->saveTip());
  addHierarchyListener(e->{if((e.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0&&!isShowing()&&running)stopping=true;});
  loadTip();
 }
 private Nozzle nozzle(){return (Nozzle)nozzles.getSelectedItem();}
 private ReferenceNozzleTip tip(){
  Nozzle n=nozzle();return n!=null&&n.getNozzleTip() instanceof ReferenceNozzleTip t?t:null;
 }
 private void loadTip(){
  var t=tip();boolean available=t!=null;
  for(var field:new JTextField[]{onLow,onHigh,offLow,offHigh})field.setEnabled(available);
  afterPick.setEnabled(available);save.setEnabled(available&&!running);
  if(!available){onLow.setText("");onHigh.setText("");offLow.setText("");offHigh.setText("");afterPick.setSelected(false);return;}
  onLow.setText(""+t.getVacuumLevelPartOnLow());onHigh.setText(""+t.getVacuumLevelPartOnHigh());
  offLow.setText(""+t.getVacuumLevelPartOffLow());offHigh.setText(""+t.getVacuumLevelPartOffHigh());
  afterPick.setSelected(t.isPartOnCheckAfterPick());
  status.setText("Наконечник • "+t.getName()+" • "+t.getMethodPartOn());
 }
 private void ui(String text,String value){
  SwingUtilities.invokeLater(()->{status.setText(text);if(value!=null)reading.setText(value);});
 }
 private static Actuator pump(Nozzle n){return n.getHead().getPumpActuator();}
 private static ReferenceNozzle reference(Nozzle n){
  if(!(n instanceof ReferenceNozzle r))throw new IllegalStateException("Потрібне штатне сопло ReferenceNozzle.");
  return r;
 }
 private static String measure(ReferenceNozzle n)throws Exception{
  return String.format(Locale.US,"%.2f",n.readVacuumLevel());
 }
 private void idle(){
  var m=Configuration.get().getMachine();
  if(m==null||!m.isEnabled()||m.isBusy()||active.get())throw new IllegalStateException("Станок має бути увімкнений і вільний.");
 }
 private void error(Throwable e){ui("Помилка • "+e.getMessage(),null);}
 private void controls(boolean on){
  running=on;nozzles.setEnabled(!on);start.setEnabled(!on);read.setEnabled(!on);stop.setEnabled(on);
  save.setEnabled(!on&&tip()!=null);
 }
 private void begin(){
  try{
   idle();Nozzle n=nozzle();ReferenceNozzle r=reference(n);Actuator p=pump(n),v=r.getExpectedVacuumActuator();
   r.getExpectedVacuumSenseActuator();
   if(p==null)throw new IllegalStateException("Для головки не призначено Vacuum Pump Actuator.");
   for(Nozzle other:n.getHead().getNozzles())if(other.getPart()!=null)
    throw new IllegalStateException("На головці є деталь. Звільніть сопла перед ручним тестом.");
   if(Boolean.TRUE.equals(p.isActuated())||Boolean.TRUE.equals(v.isActuated()))
    throw new IllegalStateException("Насос або клапан уже увімкнено. Перевірте стан актуаторів.");
   if(!active.compareAndSet(false,true))throw new IllegalStateException("Тест уже працює.");
   stopping=false;controls(true);status.setText("Увімкнення…");
   try{
    UiUtils.submitUiMachineTask((java.util.concurrent.Callable<Void>)()->{
     boolean pumpStarted=false,valveStarted=false;
     try{
      if(stopping)return null;
      pumpStarted=true;p.actuate(true);
      if(n.getHead() instanceof org.openpnp.spi.base.AbstractHead h)
       Thread.sleep(Math.max(0,h.getPumpOnWaitMilliseconds()));
      if(stopping)return null;
      valveStarted=true;v.actuate(true);
      long deadline=System.nanoTime()+120_000_000_000L;
      while(!stopping&&Configuration.get().getMachine().isEnabled()&&System.nanoTime()<deadline){
       ui("Вакуум увімкнено • автоматичне вимкнення через 120 с",measure(r));
       Thread.sleep(750);
      }
     }finally{
      try{if(valveStarted)v.actuate(false);}
      finally{if(pumpStarted)p.actuate(false);}
     }
     return null;
    },result->{active.set(false);controls(false);status.setText("Вакуум вимкнено.");},
     ex->{active.set(false);controls(false);error(ex);});
   }catch(RuntimeException ex){active.set(false);controls(false);throw ex;}
  }catch(Exception ex){error(ex);}
 }
 private void readOnce(){
  try{
   idle();ReferenceNozzle r=reference(nozzle());r.getExpectedVacuumSenseActuator();
   UiUtils.submitUiMachineTask((java.util.concurrent.Callable<String>)()->measure(r),
    value->ui("Останнє зчитування",value),this::error);
  }catch(Exception ex){error(ex);}
 }
 private static double number(JTextField field){
  double v=Double.parseDouble(field.getText().trim().replace(',','.'));
  if(!Double.isFinite(v))throw new IllegalArgumentException("Потрібне скінченне число.");
  return v;
 }
 private void saveTip(){
  try{
   if(running||Configuration.get().getMachine().isBusy())throw new IllegalStateException("Дочекайтеся завершення тесту.");
   var t=tip();if(t==null)throw new IllegalStateException("Немає встановленого наконечника.");
   double a=number(onLow),b=number(onHigh),c=number(offLow),d=number(offHigh);
   if(a>=b||c>=d)throw new IllegalArgumentException("Мінімум має бути меншим за максимум.");
   if(afterPick.isSelected()&&a<=d&&c<=b)
    throw new IllegalArgumentException("Діапазони Part On і Part Off перекриваються. Звірте покази.");
   t.setVacuumLevelPartOnLow(a);t.setVacuumLevelPartOnHigh(b);
   t.setVacuumLevelPartOffLow(c);t.setVacuumLevelPartOffHigh(d);
   t.setMethodPartOn(ReferenceNozzleTip.VacuumMeasurementMethod.Absolute);
   t.setMethodPartOff(ReferenceNozzleTip.VacuumMeasurementMethod.Absolute);
   t.setPartOnCheckAfterPick(afterPick.isSelected());
   Configuration.get().save();status.setText("Збережено • "+t.getName()+" • Absolute");
   dashboard.message("Межі вакууму збережено для "+t.getName());
  }catch(Exception ex){error(ex);}
 }
}
