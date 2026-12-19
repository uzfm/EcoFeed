package eco;
import java.awt.*;
import javax.swing.*;
import static eco.MotionIcons.*;

/** Icons for manual pin operations, tests and diagnostics. */
final class ControlIcons implements Icon {
 enum Kind { PIN,CAMERA_MARK,PIN_MARK,SIMULATE,FEED,STROKE,PICK,STATUS,RESET,DIAG,DEPTH }
 final Kind kind;
 ControlIcons(Kind kind){this.kind=kind;}
 public int getIconWidth(){return 28;}
 public int getIconHeight(){return 28;}
 public void paintIcon(Component c,Graphics graphics,int x,int y){
  Graphics2D g=(Graphics2D)graphics.create();
  try{
   g.translate(x,y);g.scale(28/32.,28/32.);
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(PALE);g.fillRoundRect(0,0,32,32,7,7);
   g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
   switch(kind){
    case PIN -> {tool(g,21);g.setColor(BLUE);g.drawOval(4,21,24,6);line(g,16,17,16,25);}
    case CAMERA_MARK -> {VisionIcons.camera(g);g.setColor(AMBER);line(g,16,3,16,9);line(g,12,6,20,6);}
    case PIN_MARK -> {tool(g,19);g.setColor(BLUE);g.drawOval(8,20,16,7);g.setColor(AMBER);line(g,16,18,16,25);}
    case SIMULATE -> {tape(g,1);g.setColor(BLUE);arrow(g,5,11,26,11);g.setColor(TEAL);g.drawOval(4,3,5,5);}
    case FEED -> {tape(g,1);g.setColor(AMBER);arrow(g,5,11,25,11);g.setColor(BLUE);line(g,24,16,24,25);}
    case STROKE -> {tape(g,1);tool(g,20);g.setColor(AMBER);arrow(g,5,11,26,11);}
    case PICK -> {VisionIcons.pocket(g,true);tool(g,15);g.setColor(BLUE);arrow(g,25,17,25,5);}
    case STATUS -> {g.setColor(TEAL);g.drawOval(5,5,22,22);g.setColor(BLUE);line(g,10,16,14,20);line(g,14,20,23,11);}
    case RESET -> {g.setColor(TEAL);g.drawArc(5,5,22,22,35,285);g.setColor(BLUE);arrow(g,20,5,26,10);}
    case DIAG -> {VisionIcons.document(g);g.setColor(AMBER);g.drawOval(15,15,9,9);line(g,23,23,29,29);}
    case DEPTH -> {
     g.setColor(TEAL);
     for(int[] a:new int[][]{{3,3,1,1},{29,3,-1,1},{3,29,1,-1},{29,29,-1,-1}}){
      line(g,a[0],a[1],a[0]+6*a[2],a[1]);line(g,a[0],a[1],a[0],a[1]+6*a[3]);
     }
     g.setColor(BLUE);g.drawOval(10,10,12,12);line(g,16,12,16,20);
     g.setColor(AMBER);arrow(g,24,11,24,24);
    }
   }
  }finally{g.dispose();}
 }
}
