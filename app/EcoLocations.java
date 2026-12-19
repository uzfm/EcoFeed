package eco;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import org.openpnp.gui.components.LocationButtonsPanel;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.model.*;
import org.openpnp.spi.Camera;
import org.openpnp.util.*;
import static eco.EcoFeed.*;

/** EcoFeed's single editor for pick and perforation coordinates. */
final class EcoLocations {
 static JPanel find(Component c){
  if(c instanceof JPanel p&&p.getBorder() instanceof TitledBorder b&&NativeText.matches(b.getTitle(),"Locations"))return p;
  if(c instanceof Container z)for(var x:z.getComponents()){var p=find(x);if(p!=null)return p;}return null;
 }
 static void install(JPanel root,EcoFeed f,Dashboard dashboard){
  JPanel panel=find(root);var wizard=VisionLabels.findWizard(root);
  if(panel==null||wizard==null||panel.getClientProperty("eco.locations")!=null)return;
  var fields=new ArrayList<JTextField>();var controls=new ArrayList<LocationButtonsPanel>();
  JButton auto=null;
  for(Component c:panel.getComponents()){
   if(c instanceof JTextField t)fields.add(t);
   if(c instanceof LocationButtonsPanel b)controls.add(b);
   if(c instanceof JButton b&&NativeText.matches(b.getText(),"Auto-Setup with Camera at Pick Location"))auto=b;
  }
  if(fields.size()!=7||controls.size()!=3||auto==null)return;
  Icon icon=auto.getIcon();
  panel.putClientProperty("eco.locations",Boolean.TRUE);
  panel.removeAll();panel.setLayout(new GridBagLayout());
  panel.setBorder(BorderFactory.createTitledBorder("Координати EcoFeed"));
  GridBagConstraints g=new GridBagConstraints();g.insets=new Insets(3,4,3,4);g.anchor=GridBagConstraints.WEST;
  for(int col=0;col<3;col++){
   g.gridx=col+1;g.gridy=0;panel.add(new JLabel("XYZ".substring(col,col+1),SwingConstants.CENTER),g);
  }
  g.gridx=5;JLabel depthHeader=new JLabel("На Z",SwingConstants.CENTER);
  depthHeader.setToolTipText("Перемістити вибраний інструмент до точки на робочу глибину.");panel.add(depthHeader,g);
  String[] names={"Деталь","Отвір 1","Отвір 2"};int[] count={3,2,2};int offset=0;
  for(int row=0;row<3;row++){
   g.gridy=row+1;g.gridx=0;panel.add(new JLabel(names[row]),g);
   for(int col=0;col<count[row];col++){
    JTextField t=fields.get(offset++);t.setColumns(8);t.setMinimumSize(t.getPreferredSize());
    t.setHorizontalAlignment(SwingConstants.RIGHT);g.fill=GridBagConstraints.HORIZONTAL;
    t.setToolTipText(names[row]+" • "+"XYZ".charAt(col)+" у координатах станка");
    g.gridx=col+1;panel.add(t,g);
   }
   g.fill=GridBagConstraints.NONE;g.gridx=4;panel.add(controls.get(row),g);
   if(row>0){
    g.gridx=3;g.fill=GridBagConstraints.HORIZONTAL;
    panel.add(DepthPoints.readout(dashboard),g);
   }
   g.gridx=5;g.fill=GridBagConstraints.NONE;
   panel.add(DepthPoints.button(panel,f,wizard,dashboard,row,names[row]),g);
  }
  for(int i=0;i<3;i++){
   var buttons=controls.get(i).getComponents();
   String name=names[i];
   String[] tips={"Перемістити камеру до ","Перемістити інструмент до ","Записати з камери: ","Записати з інструмента: "};
   int n=0;for(var c:buttons)if(c instanceof JButton b&&n<tips.length)b.setToolTipText(tips[n++]+name);
  }
  JButton setup=new JButton("Знайти всі отвори",icon);
  setup.setToolTipText("Наведіть камеру на центр деталі. Знаходить усі отвори ряду. Виберіть отвір для протяжки й підтвердьте запис XY.");
  JLabel status=new JLabel("Камера або ручне введення XY/Z");
  setup.addActionListener(e->{
   try{
    var machine=Configuration.get().getMachine();
    require(!machine.isBusy()&&machine.isHomed(),"Потрібен Home і вільний станок");
    require(!VisionLabels.hasEdits(wizard),"Спочатку збережіть або скиньте введені координати");
    setup.setEnabled(false);status.setText("Пошук отворів…");
    ToolGuard.submit((UiUtils.Thrunnable)()->{
     try{
      Camera cam=f.getCamera();Location pos=mm(cam.getLocation()),scale=mm(cam.getUnitsPerPixelAtZ());
      BufferedImage im=cam.lightSettleAndCapture();
      double sx=Math.abs(scale.getX()),sy=Math.abs(scale.getY());
      var holes=Optics.findAll(im,sx,sy);
      var positions=new ArrayList<Location>();
      for(var hole:holes)positions.add(mm(VisionUtils.getPixelLocation(cam,hole.x(),hole.y())));
      SwingUtilities.invokeLater(()->{
       try{
        require(pos.equals(mm(cam.getLocation()))&&!VisionLabels.hasEdits(wizard),"Камера або форма змінилися");
        int selected=HolePicker.choose(panel,im,holes,positions,sx,sy);
        if(selected>=0){
         require(pos.equals(mm(cam.getLocation()))&&!VisionLabels.hasEdits(wizard),"Камера або форма змінилися");
         var pair=Optics.referencePair(holes,selected,sx,sy);
         Location a=positions.get(pair.first()),b=positions.get(pair.second());
         double[] values={pos.getX(),pos.getY(),a.getX(),a.getY(),b.getX(),b.getY()};
         int[] indices={0,1,3,4,5,6};
         for(int i=0;i<values.length;i++)setLength(fields.get(indices[i]),values[i]);
         ((JTextField)dashboard.inputs[3]).setText(Integer.toString(pair.selected()));
         status.setText("Для протяжки: отвір "+pair.selected()+". Натисніть «Зберегти».");
        }else status.setText("Скасовано");
       }catch(Exception ex){failure(panel,status,ex);}finally{setup.setEnabled(true);}
      });
     }catch(Exception ex){SwingUtilities.invokeLater(()->{failure(panel,status,ex);setup.setEnabled(true);});}
    },()->{
     setup.setEnabled(true);
     if(status.getText().equals("Пошук отворів…"))status.setText("Команду скасовано.");
    });
   }catch(Exception ex){failure(panel,status,ex);setup.setEnabled(true);}
  });
  g.gridy=4;g.gridx=0;g.gridwidth=2;panel.add(setup,g);
  g.gridx=2;g.gridwidth=3;panel.add(status,g);
  g.gridx=5;g.gridwidth=1;g.weightx=1;panel.add(Box.createHorizontalGlue(),g);
  JButton overlay=new JButton("Розмітка камери");
  overlay.setToolTipText("Показати або приховати номінальні точки деталі, отворів і руху на відео.");
  overlay.addActionListener(e->{try{MapView.toggle(f);}catch(Exception ex){failure(panel,status,ex);}});
  g.gridy=5;g.gridx=0;g.gridwidth=2;g.weightx=0;panel.add(overlay,g);
  panel.revalidate();panel.repaint();
 }
 static void setLength(JTextField field,double mm){
  var units=Configuration.get().getSystemUnits();
  double v=new Length(mm,LengthUnit.Millimeters).convertToUnits(units).getValue();
  NumberFormat format=NumberFormat.getNumberInstance(Locale.US);format.setGroupingUsed(false);format.setMaximumFractionDigits(6);
  field.setText(format.format(v));
 }
 static void failure(JPanel panel,JLabel status,Exception ex){
  status.setText("Авто: "+ex.getMessage());JOptionPane.showMessageDialog(panel,ex.getMessage(),"EcoFeed",JOptionPane.ERROR_MESSAGE);
 }
}
