package eco;
import org.openpnp.model.Location;
import javax.swing.*;
import java.awt.*;
import java.util.Locale;
import java.util.Properties;
import static eco.EcoFeed.*;

final class StrokePreview extends JPanel {
 final Location[] q;
 final JSlider progress=new JSlider(0,300,0);
 final JLabel caption=new JLabel();
 final javax.swing.Timer timer=new javax.swing.Timer(25,e->step());
 final JButton play=new JButton("Пауза");
 final String[] stages={"Вхід","Протяжка","Вихід"};
 Location at(int t){
  int i=Math.min(t/100,2);double k=(t-i*100)/100.;
  Location a=q[i],b=q[i+1];
  return xyz(a.getX()+(b.getX()-a.getX())*k,a.getY()+(b.getY()-a.getY())*k,a.getZ()+(b.getZ()-a.getZ())*k);
 }
 void step(){
  if(progress.getValue()>=300){timer.stop();play.setText("Повторити");}else progress.setValue(progress.getValue()+2);
 }
 StrokePreview(Location[] points,Properties p)throws Exception{
  super(new BorderLayout(8,8));q=points;
  String tool=on(p,"useN1")?"N1":"Штифт";
  JPanel scene=new JPanel(){
   protected void paintComponent(Graphics graphics){
    super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    int t=progress.getValue(),w=getWidth(),h=getHeight();
    double k=Math.max(0,Math.min(1,(t-100)/100.));
    int start=110,end=w-110;
    double up=q[0].getZ(),bottom=q[1].getZ();
    int y=56+(int)((h-110)*(up-at(t).getZ())/(up-bottom));
    int top=56+(int)((h-110)*.8);
    int x=start+(int)((end-start)*k);
    g.setColor(new Color(22,54,66));g.fillRect(0,0,w,h);
    g.setColor(Color.WHITE);g.drawString("Профіль уздовж руху   •   "+p.getProperty("distance")+" мм   •   "+DIR[Integer.parseInt(p.getProperty("direction"))],14,20);
    g.setColor(new Color(90,196,182));g.fillRect(0,top,w,15);
    g.setColor(new Color(22,54,66));for(int j=-2;j<=2;j++)g.fillRect(x-12+j*(end-start),top,24,15);
    g.setColor(Color.WHITE);g.drawString("Стрічка (схема)",12,top-5);
    g.setColor(new Color(255,190,77));g.setStroke(new BasicStroke(2));
    g.drawLine(start,56,start,h-54);g.drawLine(start,h-54,end,h-54);g.drawLine(end,h-54,end,56);
    g.fillRect(x-6,y-36,12,36);g.drawString(tool,x+10,y-18);
    g.setColor(Color.WHITE);g.drawString("Початок",start-25,h-16);g.drawString("Кінець",end-20,h-16);g.dispose();
   }
  };
  scene.setPreferredSize(new Dimension(580,230));add(scene);
  JPanel bar=new JPanel(new BorderLayout());bar.add(progress);bar.add(play,BorderLayout.EAST);add(bar,BorderLayout.SOUTH);add(caption,BorderLayout.NORTH);
  progress.addChangeListener(e->{int t=progress.getValue();caption.setText((t==300?"Готово":stages[t/100])+"     "+fmt(at(t)));scene.repaint();});
  caption.setText("Початок     "+fmt(at(0)));
  play.addActionListener(e->{if(timer.isRunning()){timer.stop();play.setText("Далі");}else{if(progress.getValue()==300)progress.setValue(0);timer.start();play.setText("Пауза");}});
 }
 void showAt(Component owner){
  timer.start();
  try{JOptionPane.showMessageDialog(owner,this,"Simple • симуляція без руху станка • схема без масштабу",-1);}
  finally{timer.stop();}
 }
}
