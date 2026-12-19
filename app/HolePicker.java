package eco;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;
import org.openpnp.model.Location;
import static eco.EcoFeed.fmt;

/** Select the feed hole after reviewing every detected perforation. */
final class HolePicker extends JPanel {
 final BufferedImage image;
 final List<Optics.Dot> holes;
 final double sx,sy;
 final JComboBox<Integer> choice=new JComboBox<>();
 final JLabel detail=new JLabel();
 final JPanel canvas;
 int selected=-1;
 HolePicker(BufferedImage image,List<Optics.Dot> holes,List<Location> positions,double sx,double sy){
  super(new BorderLayout(6,6));this.image=image;this.holes=holes;this.sx=sx;this.sy=sy;
  canvas=new JPanel(){
   protected void paintComponent(Graphics graphics){
    super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();
    try{
     double scale=scale();int x=left(),y=top();
     g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
     g.drawImage(image,x,y,(int)Math.round(image.getWidth()*scale),(int)Math.round(image.getHeight()*scale),null);
     g.setStroke(new BasicStroke(2));
     for(int i=0;i<holes.size();i++){
      var d=holes.get(i);double cx=x+d.x()*scale,cy=y+d.y()*scale;
      double rx=.75/sx*scale,ry=.75/sy*scale;
      g.setColor(i==selected?new Color(255,170,30):Color.GREEN);
      g.drawOval((int)(cx-rx),(int)(cy-ry),(int)(2*rx),(int)(2*ry));
      g.drawString(Integer.toString(i+1),(int)(cx+rx+3),(int)(cy-ry+12));
     }
    }finally{g.dispose();}
   }
   double scale(){return Math.min(getWidth()/(double)image.getWidth(),getHeight()/(double)image.getHeight());}
   int left(){return (int)((getWidth()-image.getWidth()*scale())/2);}
   int top(){return (int)((getHeight()-image.getHeight()*scale())/2);}
  };
  double scale=Math.min(680./image.getWidth(),400./image.getHeight());
  canvas.setPreferredSize(new Dimension((int)(image.getWidth()*scale),(int)(image.getHeight()*scale)));
  canvas.addMouseListener(new MouseAdapter(){
   public void mouseClicked(MouseEvent e){
    double s=Math.min(canvas.getWidth()/(double)image.getWidth(),canvas.getHeight()/(double)image.getHeight());
    double ox=(canvas.getWidth()-image.getWidth()*s)/2,oy=(canvas.getHeight()-image.getHeight()*s)/2;
    int best=-1;double dist=Double.MAX_VALUE;
    for(int i=0;i<holes.size();i++){
     var d=holes.get(i);double delta=Math.hypot(e.getX()-ox-d.x()*s,e.getY()-oy-d.y()*s);
     if(delta<dist){dist=delta;best=i;}
    }
    if(best>=0&&dist<Math.max(16,.95/Math.min(sx,sy)*s))choice.setSelectedIndex(best);
   }
  });
  for(int i=0;i<holes.size();i++)choice.addItem(i);
  choice.setRenderer(new DefaultListCellRenderer(){
   public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
    String text=value instanceof Integer n?"Отвір "+(n+1)+" • "+fmt(positions.get(n)):"Виберіть отвір";
    return super.getListCellRendererComponent(list,text,index,selected,focus);
   }
  });
  choice.setSelectedIndex(-1);
  choice.addActionListener(e->{
   selected=choice.getSelectedIndex();
   try{
    var pair=Optics.referencePair(holes,selected,sx,sy);
    detail.setText("Для протяжки • отвір "+(selected+1)+" на кадрі, поле Motion: "+pair.selected());
   }catch(Exception ex){detail.setText("Виберіть отвір для протяжки");}
   canvas.repaint();
  });
  JPanel controls=new JPanel(new BorderLayout(4,4));
  controls.add(new JLabel("Знайдено "+holes.size()+" • виберіть отвір для протяжки на кадрі або зі списку"),BorderLayout.NORTH);
  controls.add(choice);controls.add(detail,BorderLayout.SOUTH);
  add(canvas);add(controls,BorderLayout.SOUTH);
 }
 static int choose(Component parent,BufferedImage image,List<Optics.Dot> holes,List<Location> positions,double sx,double sy){
  HolePicker picker=new HolePicker(image,holes,positions,sx,sy);
  while(JOptionPane.showConfirmDialog(parent,picker,"EcoFeed • Вибір отвору",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION){
   if(picker.selected>=0)return picker.selected;
   picker.detail.setText("Спочатку виберіть отвір для протяжки.");
  }
  return -1;
 }
}
