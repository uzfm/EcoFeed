package eco;

import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.html.HTMLDocument;

/** Local, illustrated help displayed inside the feeder property sheet. */
final class HelpView {
 static JComponent panel(){
  JEditorPane page=new JEditorPane();
  page.setEditable(false);
  try{
   Path home=Path.of(System.getProperty("eco.home"));
   Path file=home.resolve("FeederHelp-UA.html");
   page.setContentType("text/html");
   HTMLDocument doc=(HTMLDocument)page.getDocument();
   doc.setBase(home.toUri().toURL());
   page.setText(Files.readString(file,StandardCharsets.UTF_8));
   page.setCaretPosition(0);
   page.addHyperlinkListener(e->{
    if(e.getEventType()!=HyperlinkEvent.EventType.ACTIVATED)return;
    try{
     if(e.getDescription()!=null&&e.getDescription().startsWith("#"))
      page.scrollToReference(e.getDescription().substring(1));
     else if(e.getURL()!=null&&Desktop.isDesktopSupported())
      Desktop.getDesktop().browse(e.getURL().toURI());
    }catch(Exception ex){page.setToolTipText(ex.getMessage());}
   });
  }catch(Exception ex){
   page.setContentType("text/plain");
   page.setText("Не вдалося відкрити довідку EcoFeed. "+ex.getMessage());
  }
  return new JScrollPane(page);
 }
}
