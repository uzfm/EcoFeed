package eco;
import java.awt.*;
import java.awt.geom.*;
import java.util.function.IntSupplier;
import javax.swing.*;

/** Small, scale-independent diagrams for the Push-Pull Motion form. */
final class MotionIcons implements Icon {
 enum Kind {DISTANCE,Z,DIRECTION,HOLE,SPEED,TOOL,ENTER,PULL,LIFT}
 final Kind kind;final IntSupplier value;final int size;
 static final Color INK=new Color(37,65,78),TEAL=new Color(0,125,117),
  BLUE=new Color(42,112,181),AMBER=new Color(218,126,30),PALE=new Color(225,239,241);
 MotionIcons(Kind kind){this(kind,()->0,26);}
 MotionIcons(Kind kind,IntSupplier value){this(kind,value,26);}
 MotionIcons(Kind kind,IntSupplier value,int size){this.kind=kind;this.value=value;this.size=size;}
 public int getIconWidth(){return size;}
 public int getIconHeight(){return size;}
 static void line(Graphics2D g,double x,double y,double u,double v){g.draw(new Line2D.Double(x,y,u,v));}
 static void arrow(Graphics2D g,double x,double y,double u,double v){
  line(g,x,y,u,v);double a=Math.atan2(v-y,u-x),r=4;
  line(g,u,v,u-r*Math.cos(a-.65),v-r*Math.sin(a-.65));
  line(g,u,v,u-r*Math.cos(a+.65),v-r*Math.sin(a+.65));
 }
 static void tape(Graphics2D g,int selected){
  g.setColor(TEAL);g.drawRoundRect(4,17,24,8,3,3);
  for(int i=0;i<3;i++){
   g.setColor(i==selected?AMBER:TEAL);g.drawOval(7+i*8,19,4,4);
  }
 }
 static void tool(Graphics2D g,int bottom){
  g.setColor(INK);g.fillRoundRect(12,5,8,7,2,2);
  g.setColor(BLUE);g.fill(new Polygon(new int[]{12,20,18,14},new int[]{12,12,bottom,bottom},4));
 }
 public void paintIcon(Component c,Graphics graphics,int x,int y){
  Graphics2D g=(Graphics2D)graphics.create();
  try{
   g.translate(x,y);g.scale(size/32.,size/32.);
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(PALE);g.fillRoundRect(0,0,32,32,7,7);
   g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
   int n=value.getAsInt();
   switch(kind){
    case DISTANCE -> {
     tape(g,-1);g.setColor(BLUE);arrow(g,5,10,27,10);arrow(g,27,10,5,10);
     line(g,5,13,5,15);line(g,27,13,27,15);
    }
    case Z -> {tape(g,-1);tool(g,15);g.setColor(AMBER);arrow(g,24,5,24,15);}
    case DIRECTION -> {
     g.setColor(BLUE);double[] a={0,Math.PI,Math.PI/2,-Math.PI/2};
     g.translate(16,16);g.rotate(a[Math.max(0,Math.min(3,n))]);arrow(g,-10,0,10,0);
    }
    case HOLE -> {
     g.setColor(TEAL);g.drawRoundRect(3,8,26,16,4,4);
     for(int i=0;i<2;i++){
      g.setColor(n==i+1?AMBER:TEAL);g.setStroke(new BasicStroke(n==i+1?2.8f:1.5f));
      g.drawOval(7+i*12,12,7,7);
     }
    }
    case SPEED -> {
     g.setColor(TEAL);g.drawArc(5,6,22,22,0,180);
     g.setColor(BLUE);line(g,16,19,23,11);g.fillOval(14,17,4,4);
     line(g,6,19,9,19);line(g,16,8,16,11);line(g,23,19,26,19);
    }
    case TOOL -> {tool(g,23);g.setColor(TEAL);line(g,7,26,25,26);}
    case ENTER -> {tape(g,1);tool(g,14);g.setColor(AMBER);arrow(g,25,5,25,16);}
    case PULL -> {tape(g,1);tool(g,20);g.setColor(AMBER);arrow(g,5,11,26,11);}
    case LIFT -> {tape(g,-1);tool(g,12);g.setColor(AMBER);arrow(g,25,16,25,5);}
   }
  }finally{g.dispose();}
 }
 static JPanel guide(){
  JPanel p=new JPanel(new GridLayout(1,3,6,0));
  p.setBorder(BorderFactory.createTitledBorder("Послідовність руху"));
  Kind[] kinds={Kind.ENTER,Kind.PULL,Kind.LIFT};
  String[] names={"1. Вхід в отвір","2. Протяжка","3. Підйом Safe Z"};
  for(int i=0;i<3;i++){
   JLabel label=new JLabel(names[i],new MotionIcons(kinds[i],()->0,34),SwingConstants.LEFT);
   label.setBorder(BorderFactory.createEmptyBorder(3,5,3,5));p.add(label);
  }
  return p;
 }
}
