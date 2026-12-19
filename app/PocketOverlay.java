package eco;

import java.awt.*;
import java.awt.geom.Rectangle2D;
import javax.swing.*;
import org.openpnp.gui.MainFrame;
import org.openpnp.gui.components.CameraView;
import org.openpnp.gui.components.reticle.Reticle;
import org.openpnp.model.Length;
import org.openpnp.model.LengthUnit;
import org.openpnp.spi.Camera;

/** Transient display overlay; never drawn into the captured training image. */
final class PocketOverlay {
 private static final Object KEY=new Object();
 private static Timer timer;
 private static CameraView previous;
 static void flash(Camera camera,double widthMm,double heightMm){
  SwingUtilities.invokeLater(()->{
   var frame=MainFrame.get();if(frame==null)return;
   var view=frame.getCameraViews().getCameraView(camera);if(view==null)return;
   if(timer!=null)timer.stop();
   if(previous!=null){previous.removeReticle(KEY);previous.repaint();}
   previous=view;
   Reticle outline=(g,unit,sx,sy,cx,cy,vw,vh,rotation)->{
    if(sx==0||sy==0)return;
    double w=new Length(widthMm,LengthUnit.Millimeters).convertToUnits(unit).getValue()/Math.abs(sx);
    double h=new Length(heightMm,LengthUnit.Millimeters).convertToUnits(unit).getValue()/Math.abs(sy);
    Graphics2D copy=(Graphics2D)g.create();
    copy.setColor(new Color(255,210,40));copy.setStroke(new BasicStroke(3));
    copy.draw(new Rectangle2D.Double(cx-w/2,cy-h/2,w,h));copy.dispose();
   };
   view.setReticle(KEY,outline);view.repaint();
   int[] ticks={0};
   timer=new Timer(180,e->{
    ticks[0]++;
    if(ticks[0]>=4){((Timer)e.getSource()).stop();view.removeReticle(KEY);previous=null;}
    else if(ticks[0]%2==1)view.removeReticle(KEY);
    else view.setReticle(KEY,outline);
    view.repaint();
   });timer.start();
  });
 }
}
