package eco;
import javax.swing.*;
import java.awt.*;
import java.util.Map;

/** Ukrainian explanations for the Vision controls. */
final class VisionHelp {
 record Tip(String title,String text){}
 static final Map<String,Tip> TIPS=Map.ofEntries(
  Map.entry("Calibration Trigger",new Tip("Коли калібрувати","Визначає, коли OpenPnP шукає отвори стрічки камерою та уточнює XY. При першому використанні калібрує один раз, до довіри повторює до достатньої точності, при кожній подачі перевіряє щоразу. None вимикає пошук.")),
  Map.entry("Precision Average",new Tip("Середня похибка","Статистика повторюваності вимірювань калібрування. Використовуйте для оцінки стабільності камери й стрічки.")),
  Map.entry("Calibration Count",new Tip("Кількість калібрувань","Кількість вимірювань у статистиці. Після скидання статистики відлік починається заново.")),
  Map.entry("Precision wanted",new Tip("Бажана точність","Цільова точність штатного калібрування OpenPnP. Задавайте з урахуванням реальної повторюваності механіки.")),
  Map.entry("Precision Confidence Limit",new Tip("Межа довіри точності","Оцінка невизначеності статистики калібрування. Порівнюйте з бажаною точністю після серії вимірювань.")),
  Map.entry("Vision Type",new Tip("Тип Vision","ColorKeyed шукає за кольоровими ознаками, CircularSymmetry за круговою симетрією. Перевіряйте вибраний метод на кадрах своєї стрічки.")),
  Map.entry("Reset Statistics",new Tip("Скинути статистику","Очищає статистику точності калібрування. Координати фідера залишаються. Після скидання накопичте нові вимірювання.")),
  Map.entry("Edit Pipeline",new Tip("Редактор обробки","Відкриває штатний редактор OpenPnP для пошуку отворів. Перевіряйте результат етапів на кадрі камери. Зміни можуть вплинути на калібрування.")),
  Map.entry("Reset Pipeline",new Tip("Відновити обробку","Повертає штатний pipeline для вибраного типу Vision. Спочатку збережіть потрібні власні зміни pipeline.")),
  Map.entry("dx",new Tip("Зміщення етикетки X","Відстань по X від середини двох отворів до центру етикетки, у мм. Можна ввести вручну або записати з камери.")),
  Map.entry("dy",new Tip("Зміщення етикетки Y","Відстань по Y від середини двох отворів до центру етикетки, у мм. Збережіть після зміни.")),
  Map.entry("target",new Tip("Ціль камери","Абсолютні XY центру етикетки, розраховані зі зміщень. Це місце для читання OCR.")),
  Map.entry("job",new Tip("Звіряти перед Job","Під час підготовки завдання камера читає етикетку й звіряє ID компонента. Потрібні налаштована область OCR та правильна деталь фідера.")),
  Map.entry("roi",new Tip("Налаштувати область","Відкриває штатне налаштування ділянки кадру для етикетки. Розмістіть область на написі та підтвердьте.")),
  Map.entry("capture",new Tip("Записати з камери","Вручну наведіть верхню камеру на центр етикетки й натисніть кнопку. Записує зміщення XY у форму без руху. Потім збережіть.")),
  Map.entry("read",new Tip("OCR етикетки з рухом","Камера їде до збереженої цілі та читає напис. Потрібні Home, увімкнений станок і вільний шлях.")),
  Map.entry("current",new Tip("OCR поточного кадру","Читає етикетку з поточного кадру без переміщення. Зручно перевірити фокус, світло й читання.")),
  Map.entry("empty",new Tip("Навчити порожню кишеню","Наведіть камеру на центр порожньої кишені. Додає центральну область поточного кадру без руху й пошуку отворів.")),
  Map.entry("full",new Tip("Навчити деталь","Наведіть камеру на центр кишені з деталлю. Додає приклад поточного кадру без руху.")),
  Map.entry("frame",new Tip("Розпізнати кадр","Перевіряє центральну область поточного кадру без руху камери чи стрічки.")),
  Map.entry("offset",new Tip("Поправка Vision","Показує останнє виміряне зміщення стрічки. Воно оновлюється під час калібрування."))
 );
 static void attach(JComponent c,String key){
  Tip t=TIPS.get(key);if(t==null)return;
  c.setToolTipText("<html><body style='width:300px'><b>"+t.title()+"</b><br>"+t.text()+"</body></html>");
  c.getAccessibleContext().setAccessibleDescription(t.text());
 }
 static String option(Object value){
  if(value==null)return "";
  return switch(value.toString()){
   case "None"->"Вимкнено (None)";
   case "OnFirstUse"->"При першому використанні";
   case "UntilConfident"->"До достатньої точності";
   case "OnEachTapeFeed"->"При кожній подачі";
   case "OnEachJob"->"На початку завдання";
   case "ColorKeyed"->"За кольором (ColorKeyed)";
   case "CircularSymmetry"->"За круговою симетрією";
   default->value.toString();
  };
 }
 static void options(Component c){
  if(c instanceof JComboBox<?> box){
   box.setRenderer(new DefaultListCellRenderer(){
    @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
     return super.getListCellRendererComponent(list,option(value),index,selected,focus);
    }
   });
  }
 }
 static void show(Component parent){
  StringBuilder html=new StringBuilder("<html><body style='font-family:Segoe UI;font-size:12pt'><h2>Vision • камера та калібрування</h2><h3>Детекція перфорації</h3><ol><li>У «Конфігурація» перевірте координати деталі, отворів і Z деталі.</li><li>Виберіть метод пошуку та максимальне зміщення XY у міліметрах. Збережіть.</li><li>Натисніть «Калібрувати перфорацію». Камера переміститься до стрічки й уточнить зміщення.</li></ol><p>Перед подачею EcoFeed повторює пошук автоматично. Якщо зміщення перевищує ліміт, калібрування відхиляється.</p>");
  for(String key:new String[]{"Vision Type","empty","frame","offset","dx","dy","target","job","roi","capture","read","current"}){
   Tip t=TIPS.get(key);html.append("<p><b>").append(t.title()).append("</b><br>").append(t.text()).append("</p>");
  }
  html.append("<h3>Розпізнавання кишені</h3>");
  for(int i=8;i<=17;i++)html.append("<p><b>").append(EcoFeed.TITLES[i]).append("</b><br>").append(Dashboard.TIPS[i]).append("</p>");
  html.append("<p>Почніть із калібрування отворів. Для перевірки кишені навчіть порожній фон. OCR налаштовуйте окремо, якщо використовуєте етикетки.</p></body></html>");
  JEditorPane pane=new JEditorPane("text/html",html.toString());pane.setEditable(false);pane.setCaretPosition(0);
  JScrollPane scroll=new JScrollPane(pane);scroll.setPreferredSize(new Dimension(620,510));
  JOptionPane.showMessageDialog(parent,scroll,"Довідка Vision українською",JOptionPane.INFORMATION_MESSAGE);
 }
 static String ocrText(String text){
  return text.replace("Part ID    ","ID компонента    ").replace("OCR 2  ","Другий рядок    ").replace("OCR    ","Розпізнано    ");
 }
 static void showTopCam(Component parent){
  try{
   var file=java.nio.file.Path.of(System.getProperty("eco.home"),"TopCam-Calibration-UA.html");
   String html=java.nio.file.Files.readString(file,java.nio.charset.StandardCharsets.UTF_8);
   JEditorPane pane=new JEditorPane("text/html",html);
   pane.setEditable(false);pane.setCaretPosition(0);
   JScrollPane scroll=new JScrollPane(pane);scroll.setPreferredSize(new Dimension(730,580));
   JOptionPane.showMessageDialog(parent,scroll,"Калібрування TopCam українською",JOptionPane.INFORMATION_MESSAGE);
  }catch(Exception ex){
   JOptionPane.showMessageDialog(parent,ex.getMessage(),"Не вдалося відкрити довідку",JOptionPane.ERROR_MESSAGE);
  }
 }
}
