package eco;
import java.awt.*;
import javax.swing.Icon;

/** Small save icon for the EcoFeed template library. */
final class TemplateIcon implements Icon {
 public int getIconWidth(){return 20;}
 public int getIconHeight(){return 20;}
 public void paintIcon(Component c,Graphics g,int x,int y){
  Graphics2D a=(Graphics2D)g.create();
  try{
   a.translate(x,y);a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
   a.setColor(new Color(83,104,113));a.fillRoundRect(2,10,16,9,3,3);
   a.setColor(new Color(26,153,83));
   a.fill(new Polygon(new int[]{10,3,7,7,13,13,17},new int[]{1,8,8,14,14,8,8},7));
  }finally{a.dispose();}
 }
}
