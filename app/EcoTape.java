package eco;
import java.awt.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;

/** Remove native multi-part controls that EcoFeed calculates automatically. */
final class EcoTape {
 static JPanel find(Component c){
  if(c instanceof JPanel p&&p.getBorder() instanceof TitledBorder b&&NativeText.matches(b.getTitle(),"Tape Settings"))return p;
  if(c instanceof Container z)for(var x:z.getComponents()){var p=find(x);if(p!=null)return p;}return null;
 }
 static void install(JPanel root,Dashboard dashboard){
  JPanel tape=find(root);if(tape==null)return;
  Component[] items=tape.getComponents();
  Component countLabel=null,countField=null,reset=null;
  for(int i=0;i<items.length;i++){
   Component c=items[i];
   if(c instanceof JLabel l&&i+1<items.length){
    if(NativeText.matches(l.getText(),"Feed Pitch")||NativeText.matches(l.getText(),"Multiplier")){
     tape.remove(c);tape.remove(items[i+1]);
    }else if(NativeText.matches(l.getText(),"Feed Count")){countLabel=c;countField=items[i+1];}
   }
   if(c instanceof JButton b){
    if(NativeText.matches(b.getText(),"Discard Parts"))tape.remove(b);
    if(NativeText.matches(b.getText(),"Reset Feed Count"))reset=b;
   }
  }
  if(countLabel!=null&&countField!=null&&reset!=null){
   JPanel counter=new JPanel(new GridLayout(1,3,6,2));
   counter.setBorder(BorderFactory.createTitledBorder("Лічильник стрічки"));
   counter.add(countLabel);counter.add(countField);counter.add(reset);
   dashboard.attachCounter(counter);
  }
  tape.setBorder(BorderFactory.createTitledBorder("Стрічка"));
  tape.revalidate();tape.repaint();
 }
}
