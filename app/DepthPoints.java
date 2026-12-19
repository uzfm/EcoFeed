package eco;

import java.awt.*;
import java.util.Properties;
import javax.swing.*;
import javax.swing.event.*;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.model.*;
import org.openpnp.spi.*;
import org.openpnp.util.UiUtils;
import static eco.EcoFeed.*;

/** Read-only feed depth and explicit, guarded moves to the displayed points. */
final class DepthPoints {
 static JTextField readout(Dashboard dashboard){
  JTextField result=new JTextField(8);
  result.setHorizontalAlignment(SwingConstants.RIGHT);
  result.setEditable(false);result.setEnabled(false);
  result.setDisabledTextColor(new Color(85,85,85));
  result.setBackground(new Color(230,230,230));
  result.setToolTipText("Z подачі, мм. Значення з Push-Pull Motion → Z подачі. Змінюється там.");
  JTextField source=(JTextField)dashboard.inputs[1];
  Runnable update=()->result.setText(source.getText().isBlank()?"—":source.getText());
  source.getDocument().addDocumentListener(new DocumentListener(){
   public void insertUpdate(DocumentEvent e){update.run();}
   public void removeUpdate(DocumentEvent e){update.run();}
   public void changedUpdate(DocumentEvent e){update.run();}
  });
  update.run();return result;
 }
 static Location target(EcoFeed f,int row,Properties saved)throws Exception{
  Location base=mm(switch(row){case 0->f.getLocation();case 1->f.getHole1Location();case 2->f.getHole2Location();default->throw new IllegalArgumentException();});
  double z=row==0?base.getZ():num(saved,"feedZ");
  require(Double.isFinite(base.getX())&&Double.isFinite(base.getY())&&Double.isFinite(z),"Спочатку задайте координати точки та Z");
  return base.derive(null,null,z,null);
 }
 static void ready(HeadMountable tool,Location target)throws Exception{
  var machine=Configuration.get().getMachine();
  require(machine.isEnabled()&&machine.isHomed(),"Потрібні увімкнений станок і Home");
  require(tool!=null&&tool.getHead()!=null,"Виберіть сопло або головний актуатор");
  require(tool instanceof Nozzle||tool instanceof Actuator,"Для руху на глибину виберіть сопло або актуатор, не камеру");
  if(tool instanceof Nozzle n)require(n.getPart()==null,"Для перевірки глибини сопло має бути порожнім");
  Length safe=tool.getEffectiveSafeZ();
  require(safe!=null&&safe.convertToUnits(LengthUnit.Millimeters).getValue()>mm(target).getZ(),"Перевірте Safe Z інструмента та глибину");
 }
 static JButton button(JPanel parent,EcoFeed f,AbstractConfigurationWizard wizard,Dashboard dashboard,int row,String name){
  JButton b=new JButton(new ControlIcons(ControlIcons.Kind.DEPTH));
  b.getAccessibleContext().setAccessibleName("Перемістити на глибину • "+name);
  b.setToolTipText("Одразу перемістити вибраний інструмент до «"+name+"» через Safe Z. Для отворів Z береться з Push-Pull Motion.");
  b.addActionListener(e->{try{
   var selection=ToolGuard.selection();
   require(selection.tool() instanceof HeadMountable,"Виберіть інструмент");
   HeadMountable tool=(HeadMountable)selection.tool();
   Properties saved=f.settings();
   require(!VisionLabels.hasEdits(wizard),"Збережіть або перечитайте координати");
   if(row>0){
    double entered=num(dashboard.current(),"feedZ");
    require(Math.abs(entered-num(saved,"feedZ"))<0.000001,"Спочатку збережіть Z подачі");
   }
   Location goal=target(f,row,saved);ready(tool,goal);
   ToolGuard.verify(selection);
   ToolGuard.submit((UiUtils.Thrunnable)()->{
    require(saved.equals(f.settings()),"Налаштування змінилися. Повторіть команду.");
    ready(tool,goal);
    tool.getHead().moveToSafeZ();
    Location here=tool.getLocation(),xy=goal.convertToUnits(here.getUnits());
    require(mm(here).getZ()>mm(goal).getZ(),"Поточний Safe Z нижчий за ціль");
    tool.moveTo(here.derive(xy.getX(),xy.getY(),null,null));
    tool.moveTo(tool.getLocation().derive(null,null,xy.getZ(),null));
   },()->{},error->report(b,dashboard,error));
  }catch(Exception ex){report(b,dashboard,ex);}});
  return b;
 }
 static void report(JButton button,Dashboard dashboard,Throwable error){
  String reason=error.getMessage()==null?error.toString():error.getMessage();
  SwingUtilities.invokeLater(()->{
   button.setToolTipText("Рух не виконано • "+reason);
   dashboard.message("На Z • "+reason);
  });
 }
}
