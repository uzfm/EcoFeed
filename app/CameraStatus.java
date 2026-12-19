package eco;
import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import org.openpnp.gui.MainFrame;
import org.openpnp.gui.wizards.CameraConfigurationWizard;
import org.openpnp.spi.Camera;
import org.openpnp.spi.Nozzle;
import org.openpnp.spi.HeadMountable;
import org.openpnp.model.Configuration;

/** Live indicator of the tool selected in OpenPnP. */
final class CameraStatus {
 static final String KEY="eco.camera.status";
 static class Symbol implements Icon {
  boolean camera,nozzle=true;
  public int getIconWidth(){return 30;}
  public int getIconHeight(){return 30;}
  public void paintIcon(Component c,Graphics graphics,int x,int y){
   Graphics2D g=(Graphics2D)graphics.create();
   try{
    g.translate(x,y);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(Color.WHITE);g.setStroke(new BasicStroke(2.3f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    if(camera){
     g.drawRoundRect(3,9,24,16,4,4);g.drawRoundRect(9,5,10,4,2,2);g.drawOval(10,12,10,10);
     g.fillOval(22,12,3,3);
    }else if(nozzle){
     g.fillRoundRect(9,3,12,7,2,2);
     g.fill(new Polygon(new int[]{10,20,18,17,13,12},new int[]{11,11,19,26,26,19},6));
    }else{
     g.drawOval(6,6,18,18);g.drawLine(15,3,15,27);g.drawLine(3,15,27,15);
    }
   }finally{g.dispose();}
  }
 }
 static Object field(Object target,String name)throws Exception{
  var f=CameraConfigurationWizard.class.getDeclaredField(name);f.setAccessible(true);return f.get(target);
 }
 static CameraConfigurationWizard find(Component c){
  if(!c.isShowing())return null;
  if(c instanceof CameraConfigurationWizard w)return w;
  if(c instanceof Container box)for(Component child:box.getComponents()){
   var w=find(child);if(w!=null)return w;
  }
  return null;
 }
 static void install(MainFrame frame){
  JMenuBar bar=frame.getJMenuBar();
  if(bar==null||bar.getClientProperty(KEY)!=null)return;
  bar.putClientProperty(KEY,Boolean.TRUE);
  Symbol icon=new Symbol();
  JLabel symbol=new JLabel(icon);
  JLabel title=new JLabel("Інструмент");
  JLabel detail=new JLabel("Вибір");
  title.setForeground(Color.WHITE);detail.setForeground(new Color(211,238,244));
  title.setFont(title.getFont().deriveFont(Font.BOLD,12f));detail.setFont(detail.getFont().deriveFont(11f));
  JPanel text=new JPanel(new GridLayout(2,1));text.setOpaque(false);text.add(title);text.add(detail);
  JPanel badge=new JPanel(new FlowLayout(FlowLayout.LEFT,7,2));
  badge.setBackground(new Color(24,62,75));badge.setBorder(BorderFactory.createEmptyBorder(1,5,1,5));
  badge.add(symbol);badge.add(text);
  badge.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  badge.setFocusable(true);
  badge.getAccessibleContext().setAccessibleName("Активний інструмент");
  Runnable choose=()->{
   var machine=Configuration.get().getMachine();
   if(machine.isBusy()||ToolGuard.pending.get()){
    badge.setToolTipText("Дочекайтеся завершення команди.");return;
   }
   var tools=new java.util.LinkedHashSet<HeadMountable>();
   for(var head:machine.getHeads()){
    tools.addAll(head.getNozzles());tools.addAll(head.getCameras());tools.addAll(head.getActuators());
   }
   tools.addAll(machine.getCameras());tools.addAll(machine.getActuators());
   JPopupMenu popup=new JPopupMenu("Вибрати інструмент");
   ButtonGroup group=new ButtonGroup();
   var controls=frame.getMachineControls();
   for(var tool:tools){
    String name=tool.getName();
    if(tool instanceof Nozzle n){
     var tip=n.getNozzleTip();name+=" · "+(tip==null?"без наконечника":tip.getName());
    }else if(tool instanceof Camera c)name+=" · камера "+(c.getLooking()==Camera.Looking.Up?"↑":"↓");
    var item=new JRadioButtonMenuItem(name,controls.getSelectedTool()==tool);
    group.add(item);popup.add(item);
    item.addActionListener(e->{
     if(!machine.isBusy()&&!ToolGuard.pending.get())controls.setSelectedTool(tool);
    });
   }
   popup.show(badge,0,badge.getHeight());
  };
  var click=new java.awt.event.MouseAdapter(){
   public void mouseClicked(java.awt.event.MouseEvent e){if(SwingUtilities.isLeftMouseButton(e))choose.run();}
  };
  for(Component c:new Component[]{badge,symbol,text,title,detail})c.addMouseListener(click);
  badge.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"),"choose");
  badge.getActionMap().put("choose",new AbstractAction(){public void actionPerformed(java.awt.event.ActionEvent e){choose.run();}});
  bar.add(Box.createHorizontalGlue());bar.add(badge);bar.revalidate();
  Runnable refresh=()->{
   try{
    var controls=frame.getMachineControls();
    var tool=controls.getSelectedTool();var nozzle=controls.getSelectedNozzle();
    CameraConfigurationWizard wizard=null;
    for(Window window:Window.getWindows()){
     if(window instanceof Dialog||window==frame){
      wizard=find(window);if(wizard!=null)break;
     }
    }
    icon.camera=tool instanceof Camera;icon.nozzle=tool instanceof Nozzle;
    String heading=tool==null?"Інструмент не вибрано":tool.getName();
    String phase,tip;
    if(tool instanceof Nozzle n){
     var nozzleTip=n.getNozzleTip();
     phase="Наконечник: "+(nozzleTip==null?"не встановлено":nozzleTip.getName());
    }else if(tool instanceof Camera c){
     phase=c.getLooking()==Camera.Looking.Up?"Нижня камера ↑":"Верхня камера ↓";
    }else phase=tool==null?"Немає вибору":"Вибраний інструмент";
    tip="Активний інструмент. Натисніть для вибору без руху.";
    if(wizard!=null){
     Camera cam=(Camera)field(wizard,"camera");
     int step=0;
     for(int i=1;i<=2;i++){
      JButton button=(JButton)field(wizard,"btnMeasure"+i);
      Object confirm=field(wizard,"confirmMeasure"+i+"Action");
      if(button.getAction()==confirm||button.getAction() instanceof CalibrationGuard.GuardAction a&&a.confirm)step=i;
     }
     String n=nozzle==null?"не вибрано":nozzle.getName();
     var guard=CalibrationGuard.states.get(wizard);
     tip+=" Калібрування "+cam.getName()+", опорне сопло "+n+
      (guard!=null&&guard.running?". Рух виконується.":step==0?". Очікування.":". Вимір "+step+".");
    }
    if(!heading.equals(title.getText()))title.setText(heading);
    if(!phase.equals(detail.getText()))detail.setText(phase);
    badge.setToolTipText(tip);symbol.repaint();
   }catch(Exception ex){badge.setToolTipText("Стан калібрування недоступний.");}
  };
  refresh.run();
  frame.getMachineControls().addPropertyChangeListener("selectedTool",e->SwingUtilities.invokeLater(refresh));
  new Timer(500,e->{if(!frame.isDisplayable()){((Timer)e.getSource()).stop();return;}refresh.run();}).start();
 }
}
