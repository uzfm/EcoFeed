package eco;
import javax.swing.*;
import org.openpnp.model.Configuration;
import org.openpnp.machine.reference.ReferenceMachine;
import org.openpnp.gui.MainFrame;
import java.util.Locale;
public class Start {
 static boolean addUkrainianLanguage(){
  MainFrame frame=MainFrame.get();
  if(frame==null||frame.getJMenuBar()==null)return false;
  CameraStatus.install(frame);
  JMenuBar bar=frame.getJMenuBar();
  for(int i=0;i<bar.getMenuCount();i++){
   JMenu menu=bar.getMenu(i);
   if(menu==null)continue;
   for(ComponentItem item:languageMenus(menu)){
    JMenu language=item.menu;
    for(int j=0;j<language.getItemCount();j++){
     JMenuItem existing=language.getItem(j);
     if(existing!=null&&existing.getAction() instanceof MainFrame.LanguageSelectionAction a&&a.getLocale().getLanguage().equals("uk"))return true;
    }
    var action=frame.new LanguageSelectionAction(Locale.forLanguageTag("uk"));
    action.putValue(Action.NAME,"Українська");
    var entry=new JCheckBoxMenuItem(action);
    if(item.model instanceof DefaultButtonModel model&&model.getGroup()!=null)model.getGroup().add(entry);
    entry.setSelected(Configuration.get().getLocale().getLanguage().equals("uk"));
    language.add(entry);
    return true;
   }
  }
  return false;
 }
 record ComponentItem(JMenu menu,ButtonModel model){}
 static java.util.List<ComponentItem> languageMenus(JMenu menu){
  var found=new java.util.ArrayList<ComponentItem>();
  for(int i=0;i<menu.getItemCount();i++){
   JMenuItem child=menu.getItem(i);
   if(child==null)continue;
   if(child.getAction() instanceof MainFrame.LanguageSelectionAction){
    found.add(new ComponentItem(menu,child.getModel()));break;
   }
   if(child instanceof JMenu sub)found.addAll(languageMenus(sub));
  }
  return found;
 }
 public static void main(String[] args) throws Exception {
  if(System.getProperty("configDir")==null) throw new Exception("Use EcoFeed launcher");
  CalibrationGuard.install();
  org.openpnp.Main.main(args);
  SwingUtilities.invokeLater(()->{
   Timer t=new Timer(500,e->{
    try {
     if(Configuration.isInstanceInitialized() && Configuration.get().getMachine() instanceof ReferenceMachine m){
      if(!m.getCompatibleFeederClasses().contains(EcoFeed.class)) m.registerFeederClass(EcoFeed.class);
      if(addUkrainianLanguage())((Timer)e.getSource()).stop();
     }
    }catch(Exception ex){ex.printStackTrace();}
   });t.start();
  });
 }
}
