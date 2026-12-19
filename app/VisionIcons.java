package eco;
import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import static eco.MotionIcons.line;
import static eco.MotionIcons.arrow;
import static eco.MotionIcons.INK;
import static eco.MotionIcons.TEAL;
import static eco.MotionIcons.BLUE;
import static eco.MotionIcons.AMBER;
import static eco.MotionIcons.PALE;

/** Vision diagrams shared by the calibration, pocket and OCR controls. */
final class VisionIcons implements Icon {
 enum Kind {TRIGGER,PRECISION,COUNT,LIMIT,PIPELINE,RESET,CAMERA,WIDTH,HEIGHT,MATCH,SHIFT,INTERVAL,
  BEFORE,AUTO,AFTER,POST,EMPTY,FULL,FRAME,OCR,LABEL,X,Y,TARGET,CAPTURE,ROI}
 final Kind kind;
 VisionIcons(Kind kind){this.kind=kind;}
 public int getIconWidth(){return 26;}
 public int getIconHeight(){return 26;}
 static void camera(Graphics2D g){
  g.setColor(INK);g.drawRoundRect(5,10,22,15,3,3);g.drawRoundRect(10,7,9,3,2,2);
  g.setColor(BLUE);g.drawOval(12,13,8,8);
 }
 static void pocket(Graphics2D g,boolean full){
  g.setColor(TEAL);g.drawRoundRect(4,7,24,19,4,4);g.drawRoundRect(8,11,16,11,3,3);
  if(full){g.setColor(AMBER);g.fillRoundRect(12,13,8,7,2,2);}
 }
 static void target(Graphics2D g){
  g.setColor(BLUE);g.drawOval(7,7,18,18);g.drawOval(12,12,8,8);
  line(g,16,3,16,10);line(g,16,22,16,29);line(g,3,16,10,16);line(g,22,16,29,16);
 }
 static void document(Graphics2D g){
  g.setColor(TEAL);g.drawRoundRect(7,4,18,24,2,2);
  line(g,11,10,21,10);line(g,11,15,21,15);line(g,11,20,18,20);
 }
 public void paintIcon(Component c,Graphics graphics,int x,int y){
  Graphics2D g=(Graphics2D)graphics.create();
  try{
   g.translate(x,y);g.scale(26/32.,26/32.);
   g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   g.setColor(PALE);g.fillRoundRect(0,0,32,32,7,7);
   g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
   switch(kind){
    case TRIGGER -> {camera(g);g.setColor(AMBER);g.fillOval(22,4,6,6);}
    case PRECISION -> {target(g);g.setColor(AMBER);g.fillOval(14,14,4,4);}
    case COUNT -> {
     g.setColor(TEAL);for(int i=0;i<3;i++)g.drawRoundRect(5+i*8,9,5,15,2,2);
    }
    case LIMIT -> {
     g.setColor(TEAL);g.drawRect(5,12,22,9);g.setColor(AMBER);line(g,22,7,22,25);
    }
    case PIPELINE -> {
     g.setColor(BLUE);for(int i=0;i<3;i++)g.drawRoundRect(3+i*10,12,6,8,2,2);
     g.setColor(TEAL);line(g,9,16,13,16);line(g,19,16,23,16);
    }
    case RESET -> {
     g.setColor(TEAL);g.drawArc(6,6,20,20,35,285);
     g.setColor(BLUE);arrow(g,20,6,25,10);
    }
    case CAMERA -> camera(g);
    case WIDTH,HEIGHT,SHIFT,INTERVAL -> {
     if(kind==Kind.INTERVAL){
      g.setColor(TEAL);g.drawOval(6,6,20,20);g.setColor(BLUE);line(g,16,16,16,10);line(g,16,16,21,19);
     }else{
      g.setColor(TEAL);g.drawRect(8,8,16,16);g.setColor(BLUE);
      if(kind==Kind.WIDTH){arrow(g,5,16,27,16);arrow(g,27,16,5,16);}
      if(kind==Kind.HEIGHT){arrow(g,16,5,16,27);arrow(g,16,27,16,5);}
      if(kind==Kind.SHIFT){arrow(g,11,21,24,9);g.setColor(AMBER);g.fillOval(8,18,5,5);}
     }
    }
    case MATCH -> {pocket(g,true);g.setColor(BLUE);line(g,20,6,23,9);line(g,23,9,28,4);}
    case BEFORE,AFTER -> {
     pocket(g,kind==Kind.AFTER);g.setColor(BLUE);
     g.draw(new Arc2D.Double(9,2,14,9,0,180,Arc2D.OPEN));g.draw(new Arc2D.Double(9,2,14,9,180,180,Arc2D.OPEN));
     g.setColor(AMBER);g.fillOval(14,5,4,4);
    }
    case POST -> {pocket(g,false);MotionIcons.tool(g,13);g.setColor(AMBER);arrow(g,25,15,25,4);}
    case AUTO -> {pocket(g,false);g.setColor(BLUE);arrow(g,5,10,26,10);}
    case EMPTY -> pocket(g,false);
    case FULL -> pocket(g,true);
    case FRAME -> {camera(g);g.setColor(TEAL);line(g,4,4,9,4);line(g,4,4,4,8);line(g,28,4,23,4);line(g,28,4,28,8);}
    case OCR -> {document(g);g.setColor(BLUE);g.drawArc(16,17,9,9,0,360);line(g,23,24,28,29);}
    case LABEL -> document(g);
    case ROI -> {camera(g);g.setColor(TEAL);line(g,3,5,9,5);line(g,3,5,3,10);line(g,29,27,23,27);line(g,29,27,29,22);}
    case X, Y -> {
     g.setColor(TEAL);line(g,8,24,8,7);line(g,8,24,26,24);g.setColor(BLUE);
     if(kind==Kind.X)arrow(g,8,24,27,24);else arrow(g,8,24,8,5);
    }
    case TARGET -> target(g);
    case CAPTURE -> {camera(g);g.setColor(AMBER);arrow(g,24,3,24,10);}
   }
  }finally{g.dispose();}
 }
 static Kind field(int i){
  return switch(i){
   case 8->Kind.WIDTH;case 9->Kind.HEIGHT;case 10->Kind.MATCH;case 11->Kind.LIMIT;
   case 12->Kind.SHIFT;case 13->Kind.INTERVAL;case 14->Kind.BEFORE;case 15->Kind.AUTO;
   case 16->Kind.AFTER;case 17->Kind.POST;default->Kind.CAMERA;
  };
 }
 static void icon(AbstractButton b,Kind kind){if(b!=null)b.setIcon(new VisionIcons(kind));}
 static void pocketButtons(JPanel p){
  for(Component c:p.getComponents())if(c instanceof AbstractButton b){
   Kind k=switch(b.getText()){
    case "Навчити • порожньо"->Kind.EMPTY;case "Навчити • деталь"->Kind.FULL;
    case "Розпізнати кадр"->Kind.FRAME;case "Поправка Vision"->Kind.SHIFT;default->null;
   };if(k!=null){
    icon(b,k);
    String key=switch(k){case EMPTY->"empty";case FULL->"full";case FRAME->"frame";case SHIFT->"offset";default->null;};
    if(key!=null)VisionHelp.attach(b,key);
   }
  }
 }
}
