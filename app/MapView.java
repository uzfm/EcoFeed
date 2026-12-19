package eco;
import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import org.openpnp.gui.MainFrame;
import org.openpnp.gui.components.CameraView;
import org.openpnp.machine.reference.feeder.ReferencePushPullFeeder;
import org.openpnp.model.*;
import org.openpnp.spi.Camera;
import static eco.EcoFeed.*;
class MapView {
 static final String KEY="eco.geometry";
 static void toggle(EcoFeed f)throws Exception{
  Camera cam=f.getCamera();
  CameraView view=MainFrame.get().getCameraViews().getCameraView(cam);
  require(view!=null,"Відкрийте верхню камеру");
  if(view.getReticle(KEY)!=null){view.removeReticle(KEY);return;}
  view.setReticle(KEY,(g,units,dx,dy,cx,cy,w,h,rotation)->{
   if(dx==0||dy==0)return;
   Graphics2D a=(Graphics2D)g.create();
   try{
    Location c=mm(cam.getLocation());
    double sx=new Length(Math.abs(dx),units).convertToUnits(LengthUnit.Millimeters).getValue();
    double sy=new Length(Math.abs(dy),units).convertToUnits(LengthUnit.Millimeters).getValue();
    Location[] p={f.getLocation(),f.getHole1Location(),f.getHole2Location(),f.getFeedStartLocation(),f.getFeedMid1Location(),f.getFeedMid2Location(),f.getFeedMid3Location(),f.getFeedEndLocation()};
    String[] labels={"Pick","H1","H2","Start","1","2","3","End"};
    a.setStroke(new BasicStroke(2));a.setFont(new Font("SansSerif",Font.BOLD,13));
    double lastX=0,lastY=0;boolean previous=false;
    for(int i=0;i<p.length;i++){
     if(!p[i].isInitialized()){previous=false;continue;}
     Location l=mm(p[i]);double x=cx+(l.getX()-c.getX())/sx,y=cy-(l.getY()-c.getY())/sy;
     a.setColor(i==0?Color.YELLOW:i<3?Color.GREEN:Color.CYAN);
     double r=i==1||i==2?.75/sx:6;
     a.draw(new Ellipse2D.Double(x-r,y-r,2*r,2*r));
     if(i>3&&previous)a.draw(new Line2D.Double(lastX,lastY,x,y));
     a.drawString(labels[i],(float)x+8,(float)y-6);
     lastX=x;lastY=y;previous=true;
    }
    a.setColor(Color.YELLOW);a.drawString("EcoFeed "+f.getName()+"  |  XY nominal",12,22);
   }finally{a.dispose();}
  });
 }
 static void map(JComponent owner,EcoFeed f){
  var feeders=Configuration.get().getMachine().getFeeders().stream().filter(t->t instanceof EcoFeed).map(t->(EcoFeed)t).toList();
  var xs=feeders.stream().mapToDouble(t->mm(t.getLocation()).getX()).summaryStatistics();
  var ys=feeders.stream().mapToDouble(t->mm(t.getLocation()).getY()).summaryStatistics();
  double scale=Math.min(500/Math.max(1,xs.getMax()-xs.getMin()),240/Math.max(1,ys.getMax()-ys.getMin()));
  var graph=new JPanel(){
   protected void paintComponent(Graphics graphics){
    super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics;
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    int n=0;for(var t:feeders){
     Location p=mm(t.getLocation());int x=34+(int)Math.round((p.getX()-xs.getMin())*scale),y=270-(int)Math.round((p.getY()-ys.getMin())*scale);
     g.setColor(t==f?new Color(178,80,9):t.isEnabled()?new Color(0,108,91):Color.GRAY);
     g.fillOval(x-6,y-6,12,12);g.drawString(""+(++n),x+10,y);
    }
   }
  };graph.setPreferredSize(new Dimension(610,300));graph.setBackground(Color.WHITE);
  StringBuilder list=new StringBuilder();int n=0;for(var t:feeders)list.append(++n+"   "+t.getName()+"   "+fmt(t.getLocation())+"   "+(t.isEnabled()?"ON":"OFF")+"\n");
  JTextArea text=new JTextArea(list.toString(),7,46);text.setEditable(false);
  JOptionPane.showMessageDialog(owner,new Object[]{graph,new JScrollPane(text)},"EcoFeed • XY  (X →   Y ↑)",-1);
 }
}
