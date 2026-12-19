package eco;
import org.openpnp.spi.Nozzle;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.nio.file.*;
import javax.swing.*;
import org.openpnp.model.Configuration;
import org.openpnp.model.Location;
import org.openpnp.model.LengthUnit;
import org.openpnp.spi.Camera;
import org.openpnp.spi.Actuator;
import org.openpnp.util.UiUtils;
import org.openpnp.util.VisionUtils;
import static eco.EcoFeed.*;
import org.openpnp.machine.reference.feeder.ReferencePushPullFeeder;

class Dashboard extends JPanel {
 final EcoFeed f;
 static final String[] TIPS={
  "Номінальний крок стрічки за цикл. Калібрована поправка задається окремо.",
  "Абсолютна координата Z кінчика під час протяжки в системі вибраного інструмента.",
  "Напрямок протяжки за осями станка. Right = +X, Left = −X, Forward = −Y, Back = +Y.",
  "Номер отвору перфорації, у який входить штифт перед протяжкою. Звірте H1 або H2 на розмітці.",
  "Швидкість лише горизонтальної протяжки стрічки у відсотках від загальної швидкості станка. Під’їзд, опускання та піднімання використовують загальну швидкість.",
  "Спільна додаткова поправка X для Simple. Врахуйте наявне зміщення приводу в OpenPnP.",
  "Спільна додаткова поправка Y для Simple. Врахуйте наявне зміщення приводу в OpenPnP.",
  "",
  "Приблизна ширина області пошуку в мм. Охопіть кишеню та невелику частину фону. Розмір деталі не задається.",
  "Приблизна висота області пошуку в мм. Уникайте сусідніх кишень. Після зміни навчіть порожню кишеню знову.",
  "Визначає поріг впевненості навченої моделі. Перевірте результат на нових порожніх і заповнених кишенях.",
  "Кожен запит виконує щонайбільше одну протяжку. Повторний запит починається з перевірки кишені.",
  "Гранична довжина вектора поправки Vision у площині XY. Перевищення блокує подачу.",
  "Повторне калібрування через N циклів при активному Vision. OnEachTapeFeed перевіряє кожну подачу.",
  "Камера перевіряє кишеню перед забором. Якщо деталь уже є, додаткової протяжки не буде.",
  "Порожня кишеня запускає одну протяжку. Перевірка обов’язкова.",
  "Після протяжки камера обов’язково перевіряє наявність деталі.",
  "Після забору голова з деталлю переміститься для перевірки порожньої кишені. Перевірте зазори.",
  "Під час підготовки Job камера їде до етикетки. Потрібна налаштована OCR Region зі зміщенням.",
  "Дозволяє рух після збереження. Для запису координат галочка не потрібна. Спочатку звірте механіку та координати.",
  "У режимі Simple замість актуатора працює порожнє сопло N1. Поправки X/Y можуть бути нульовими. Штатні Head Offsets зберігаються.",
  "Максимальна зміна довжини наступної протяжки в обидва боки. 0 вимикає автопоправку. Початкове значення 0,3 мм.",
  "Постійна поправка до довжини руху штифта. Кнопка «Калібрована подача» пропонує значення за вимірюванням отворів."
 };
 final JLabel zPreview=new JLabel();
 double pickZValue()throws Exception{
  return mm(f.getLocation()).getZ();
 }
 void updateZ(){
  try{
   Properties p=current();
   double feed=num(p,"feedZ"),pick=pickZValue();
   zPreview.setText(String.format(Locale.US,"Z деталі %.3f мм  •  Z подачі %.3f мм  •  Підйом: Safe Z",pick,feed));
   zPreview.setForeground(new Color(0,105,84));
  }catch(Exception e){zPreview.setText("Підйом: штатний Safe Z інструмента");}
 }
 void watchZ(){
  javax.swing.event.DocumentListener listener=new javax.swing.event.DocumentListener(){
   public void insertUpdate(javax.swing.event.DocumentEvent e){updateZ();}
   public void removeUpdate(javax.swing.event.DocumentEvent e){updateZ();}
   public void changedUpdate(javax.swing.event.DocumentEvent e){updateZ();}
  };
  ((JTextField)inputs[1]).getDocument().addDocumentListener(listener);
  updateZ();
 }
 final JComponent[] inputs=new JComponent[KEYS.length];
 final JLabel[] fieldLabels=new JLabel[KEYS.length];
 final JLabel note=new JLabel("EcoFeed • Прив’язка до перфорації");
 final JTabbedPane tabs=new JTabbedPane();
 JPanel dock;
 Sheet[] sheets;
 final class Sheet extends JPanel {
  Sheet(){super(new BorderLayout(6,6));}
  Dashboard owner(){return Dashboard.this;}
 }
 JTabbedPane group(){
  if(sheets!=null)for(var s:sheets){
   var p=SwingUtilities.getAncestorOfClass(JTabbedPane.class,s);
   if(p instanceof JTabbedPane t)return t;
  }
  return getParent() instanceof JTabbedPane t?t:null;
 }
 Component uiParent(){
  if(sheets!=null)for(var s:sheets)if(s.isShowing())return s;
  return this;
 }
 JPanel configurationPanel(JPanel config){
  var wizard=VisionLabels.findWizard(config);
  if(wizard!=null){
   for(String field:new String[]{"btnApply","btnReset"}){
    AbstractButton b=VisionLabels.wizardButton(wizard,field);if(b!=null)b.setVisible(false);
   }
  }
  JPanel wrapper=new JPanel(new BorderLayout(0,4));
  JPanel general=new JPanel();general.setLayout(new BoxLayout(general,BoxLayout.Y_AXIS));
  JPanel mode=new JPanel(new FlowLayout(FlowLayout.LEFT));
  mode.setBorder(BorderFactory.createTitledBorder("Режим нового фідера"));
  newFeeder.setToolTipText("Спочатку перевіряє відкриті кишені вздовж стрічки та використовує їх без протяжки.");
  pocketCount.setToolTipText("Кількість послідовних відкритих кишень від точки забору в напрямку руху стрічки.");
  mode.add(newFeeder);mode.add(new JLabel("Відкритих кишень"));mode.add(pocketCount);
  general.add(mode);general.add(LabelReview.panel(f));
  wrapper.add(general,BorderLayout.NORTH);
  wrapper.add(config,BorderLayout.CENTER);JPanel buttons=new JPanel();
  button(buttons,"Зберегти",this::saveUI);button(buttons,"Перечитати",this::reloadUI);
  button(buttons,"Довідка UA",()->Desktop.getDesktop().browse(Path.of(System.getProperty("eco.home"),"Help-UA.html").toUri()));
  wrapper.add(buttons,BorderLayout.SOUTH);return wrapper;
 }
 java.util.List<org.openpnp.gui.support.AbstractConfigurationWizard> wizards(){
  var result=new ArrayList<org.openpnp.gui.support.AbstractConfigurationWizard>();
  if(group()!=null)for(Component c:group().getComponents()){
   var w=VisionLabels.findWizard(c);if(w!=null&&!result.contains(w))result.add(w);
  }
  return result;
 }
 JPanel sheet(int index){
  if(sheets==null){
   Component[] pages=new Component[tabs.getTabCount()];
   for(int i=0;i<pages.length;i++)pages[i]=tabs.getComponentAt(i);
   tabs.removeAll();sheets=new Sheet[pages.length];
   for(int i=0;i<pages.length;i++){
    Sheet s=sheets[i]=new Sheet();s.add(pages[i],BorderLayout.CENTER);
    JLabel version=new JLabel("EcoFeed • Training Folder 2026.12.18");
    version.setForeground(new Color(0,105,84));version.setBorder(BorderFactory.createEmptyBorder(2,8,2,8));
    s.add(version,BorderLayout.NORTH);
    if(i==0){
     JPanel header=new JPanel(new BorderLayout());header.add(version,BorderLayout.WEST);header.add(note,BorderLayout.CENTER);
     s.add(header,BorderLayout.NORTH);s.add(dock,BorderLayout.SOUTH);
    }
    else if(i!=6){
     JPanel bottom=new JPanel(new BorderLayout(0,3)),messages=new JPanel(new BorderLayout(0,2));
     JTextArea hint=new JTextArea(),log=new JTextArea();
     hint.setDocument(description.getDocument());hint.setEditable(false);hint.setLineWrap(true);hint.setWrapStyleWord(true);
     hint.setFocusable(false);hint.setFont(description.getFont());hint.setBackground(description.getBackground());
     hint.setForeground(description.getForeground());hint.setMargin(description.getMargin());hint.setRows(2);hint.setColumns(36);
     log.setDocument(console.getDocument());log.setEditable(false);log.setLineWrap(true);log.setWrapStyleWord(true);
     log.setFont(console.getFont());log.setBackground(console.getBackground());log.setForeground(console.getForeground());
     log.setMargin(console.getMargin());log.setRows(3);log.setColumns(32);
     messages.add(new JScrollPane(hint),BorderLayout.NORTH);messages.add(new JScrollPane(log),BorderLayout.CENTER);
     bottom.add(messages,BorderLayout.CENTER);JPanel buttons=new JPanel();
     button(buttons,"Зберегти",this::saveUI);button(buttons,"Перечитати",this::reloadUI);
     button(buttons,"Довідка UA",()->Desktop.getDesktop().browse(Path.of(System.getProperty("eco.home"),"Help-UA.html").toUri()));
     bottom.add(buttons,BorderLayout.SOUTH);s.add(bottom,BorderLayout.SOUTH);
    }
   }
  }
  return sheets[index];
 }
 void attachVision(JPanel vision){
  JPanel page=sheet(1);
  JScrollPane scroll=(JScrollPane)((BorderLayout)page.getLayout()).getLayoutComponent(BorderLayout.CENTER);
  if(scroll.getViewport().getView()==vision)return;
  JPanel frame=(JPanel)scroll.getViewport().getView();
  Component pocket=((BorderLayout)frame.getLayout()).getLayoutComponent(BorderLayout.NORTH);
  if(pocket instanceof JPanel p)p.setBorder(BorderFactory.createTitledBorder("Розпізнавання кишені"));
  frame.remove(pocket);
  if(vision.getParent()!=null)vision.getParent().remove(vision);
  vision.add(pocket,Math.min(1,vision.getComponentCount()));
  vision.setBorder(BorderFactory.createTitledBorder("Vision • камера, перфорація й етикетка"));
  scroll.setViewportView(vision);
 }
 void attachCounter(JPanel counter){
  JPanel page=sheet(4);
  JScrollPane scroll=(JScrollPane)((BorderLayout)page.getLayout()).getLayoutComponent(BorderLayout.CENTER);
  JPanel frame=(JPanel)scroll.getViewport().getView();
  Component controls=((BorderLayout)frame.getLayout()).getLayoutComponent(BorderLayout.NORTH);
  frame.remove(controls);
  JPanel stack=new JPanel();stack.setLayout(new BoxLayout(stack,BoxLayout.Y_AXIS));
  stack.add(counter);stack.add(controls);frame.add(stack,BorderLayout.NORTH);
 }
 interface Work{void run()throws Exception;}
 void fail(Exception x){message("Помилка • "+(x.getMessage()==null?x.toString():x.getMessage()));}
 final JTextArea console=new JTextArea(3,32);
 final JTextArea testStatus=new JTextArea(4,48);
 final JTextArea modelStatus=new JTextArea(3,44);
 void modelNotice(String text,Color color){
  if(!SwingUtilities.isEventDispatchThread()){
   SwingUtilities.invokeLater(()->modelNotice(text,color));return;
  }
  modelStatus.setText(text);modelStatus.setCaretPosition(0);
  modelStatus.setBackground(color);modelStatus.setForeground(new Color(20,48,58));
 }
 void refreshModelStatus(){
  try{
   Path file=f.dir().resolve("pocket-model.bin");
   if(!f.modelCurrent()){
    modelNotice("Модель потребує навчання. Приклади • порожньо: "+f.trainingSamples("empty").size()
      +" / деталь: "+f.trainingSamples("full").size()+". Натисніть «Навчити модель».",new Color(255,241,207));
   }else{
    var m=PocketML.read(file);
    modelNotice("Модель готова • порожньо: "+m.empty()+" / деталь: "+m.full()
      +"\nПеревірка на відкладених кадрах: "+m.correct()+" із "+m.tested()+".",
      m.correct()*4>=m.tested()*3?new Color(218,244,230):new Color(255,225,205));
   }
  }catch(Exception ex){modelNotice("Не вдалося прочитати стан моделі • "+ex.getMessage(),new Color(255,220,214));}
 }
 void fitModel(Properties p,JPanel controls){
  modelNotice("Триває навчання моделі…",new Color(222,239,248));
  for(Component c:controls.getComponents())c.setEnabled(false);
  new SwingWorker<PocketML.Model,Void>(){
   protected PocketML.Model doInBackground()throws Exception{return f.trainVision(p);}
   protected void done(){
    try{
     var m=get();refreshModelStatus();
     message("Модель навчено • перевірка "+m.correct()+"/"+m.tested());
    }catch(Exception ex){
     Throwable cause=ex.getCause()==null?ex:ex.getCause();
     modelNotice("Навчання не завершено • "+cause.getMessage(),new Color(255,220,214));
     message("Помилка навчання • "+cause.getMessage());
    }finally{for(Component c:controls.getComponents())c.setEnabled(true);}
   }
  }.execute();
 }
 final JPanel simulationArea=new JPanel(new BorderLayout());
 StrokePreview preview;
 void simulate()throws Exception{
  Properties p=current();
  StrokePreview next=new StrokePreview(f.previewPath(p),p);
  if(preview!=null)preview.timer.stop();
  preview=next;simulationArea.removeAll();simulationArea.add(next);
  simulationArea.setVisible(true);simulationArea.revalidate();simulationArea.repaint();
  next.timer.start();
  message("Симуляція запущена. Руху станка немає. Якщо Safe Z не задано, схема показує умовний підйом на 5 мм.");
 }
 final JCheckBox simple=new JCheckBox("Розраховувати точки Simple при збереженні");
 final JComboBox<Object> motionTool=new JComboBox<>();
 static final String NO_TOOL="Оберіть актуатор", N1_TOOL="Сопло N1";
 boolean loadingTool,toolChosen;
 void initMotionTool(){
  motionTool.addItem(NO_TOOL);motionTool.addItem(N1_TOOL);
  var machine=Configuration.get().getMachine();
  var tools=new LinkedHashSet<Actuator>();
  for(var head:machine.getHeads())tools.addAll(head.getActuators());
  for(var tool:tools)motionTool.addItem(tool);
  motionTool.setRenderer(new DefaultListCellRenderer(){
   @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
    return super.getListCellRendererComponent(list,value instanceof Actuator a?a.getName():value,index,selected,focus);
   }
  });
  motionTool.addActionListener(e->{
   if(loadingTool)return;
   toolChosen=true;((JCheckBox)inputs[20]).setSelected(N1_TOOL.equals(motionTool.getSelectedItem()));
  });
  motionTool.setToolTipText("Один інструмент для входу в отвір і протяжки. Після протяжки підйом автоматичний.");
 }
 boolean testing;
 final JCheckBox newFeeder=new JCheckBox("Новий фріфідер");
 final JSpinner pocketCount=new JSpinner(new SpinnerNumberModel(4,1,16,1));
 void message(String text){
  if(!SwingUtilities.isEventDispatchThread()){SwingUtilities.invokeLater(()->message(text));return;}
  if(console.getLineCount()>120)console.setText("");
  console.append((console.getDocument().getLength()==0?"":"\n")+text);
  console.setCaretPosition(console.getDocument().getLength());
  testStatus.setText(text);testStatus.setCaretPosition(0);
 }
 boolean ask(String s){return JOptionPane.showOptionDialog(uiParent(),s,"EcoFeed",0,2,null,new String[]{"Застосувати","Скасувати"},"Скасувати")==0;}
 void info(String s){SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(uiParent(),s,"EcoFeed",1));}
 final JTextArea description=new JTextArea(2,36);
 final java.util.List<JButton> manualPin=new ArrayList<>();
 String explain(String name){
  return switch(name){
   case "Симуляція протяжки" -> "Без руху станка. Показує вхід, протяжку й вихід за поточними полями Simple. Повзунком можна переглянути кожну точку.";
   case "Забір без протяжки" -> "Реальний забір вибраним соплом за номінальними координатами. Без подачі та Vision. Деталь залишиться на соплі.";
   case "Тестова подача" -> "Перевіряє кишеню. Якщо порожня, робить одну протяжку й перевіряє знову. За наявності деталі виконує забір.";
   case "Тестова протяжка" -> "Один механічний цикл за записаними отворами, Z і напрямком. Без Vision та вакууму.";
   case "Калібрована подача" -> "Одна реальна протяжка. Камера вимірює отвори до та після руху. Після вимірювання можна зберегти поправку.";
   case "Auto Setup • отвори" -> "Знімає поточний кадр зверху. Після підтвердження записує XY деталі та двох отворів. Перед цим наведіть камеру на деталь.";
   case "Координати" -> "Показує Pick, отвори, збережену траєкторію і розрахунок Simple. Без запису та руху.";
   case "Розмітка камери ON/OFF" -> "Показує або прибирає на відео номінальні точки деталі, отворів і приводу.";
   case "Навчити • порожньо" -> "Наведіть камеру на центр порожньої кишені. Зберігає центральну область кадру без руху й пошуку отворів.";
   case "Навчити • деталь" -> "Наведіть камеру на центр кишені з деталлю. Додає приклад поточного кадру без руху.";
   case "Навчити модель" -> "Навчає класифікатор на зібраних прикладах. Частину кадрів відкладає для перевірки. Камера не рухається.";
   case "Стан моделі" -> "Показує кількість навчальних прикладів і результат перевірки збереженої моделі.";
   case "Відкрити каталог" -> "Відкриває папки empty і full для перегляду та редагування навчальних кадрів. Після змін навчіть модель знову.";
   case "Очистити навчання" -> "Переносить усі приклади в резервну папку.";
   case "Показати контури" -> "Показує центральну область поточного кадру та її контури без руху.";
   case "Перевірити останній забір" -> "Повторно перевіряє саме попередню кишеню камерою. Забору й протяжки немає.";
   case "Розпізнати кадр" -> "Перевіряє центральну область поточного кадру без руху та пошуку отворів.";
   case "Pin Check • нижня камера" -> "Необов’язкова перевірка кінчика нижньою камерою. Спочатку вручну наведіть кінчик. Для N1 достатньо штатного калібрування.";
   case "Поправка Vision" -> "Показує поточну поправку за перфорацією. Це калібрування стрічки, окреме від калібрування сопла.";
   case "1. Мітка камерою" -> "Для окремого штифта. Запам’ятовує координати камери над міткою. Сопло N1 використовує калібрування OpenPnP.";
   case "2. Штифт на мітці" -> "Для окремого штифта. Обчислює поправку XY за тією самою міткою. Для N1 ручна прив’язка не потрібна.";
   case "Статистика" -> "Підраховує за журналом забори, спроби подачі, порожні кадри та блокування.";
   case "AI OCR • цей кадр" -> "Читає етикетку у поточному кадрі й показує збіг із parts.xml без зміни деталі.";
   case "Записати з камери" -> "Наведіть камеру на центр етикетки. Кнопка читає її XY і записує зміщення від середини отворів у поля. Руху немає.";
   case "OCR етикетки • РУХ" -> "Переміщує камеру до збереженої цілі етикетки та читає її. Потрібні Home і вільна зона руху.";
   case "Карта фідерів" -> "Показує розташування фідерів на площині XY та їхній стан.";
   case "Журнал і фото" -> "Відкриває папку фідера з еталонами, знімками та журналом подій.";
   case "Стан" -> "Показує лічильник і причину STOP, якщо подачу заблоковано.";
   case "Зняти STOP" -> "Прибирає запис STOP після усунення причини. Руху немає. Дозвіл робочої подачі не змінюється.";
   case "Перевірити блокування" -> "Перевіряє збережені умови подачі без руху. У консолі показує кожну перевірку та її причину.";
   case "Зняти блокування" -> "Видаляє запис STOP цього фідера після усунення причини. Руху немає. Інші умови подачі залишаються чинними.";
   case "Зберегти" -> "Зберігає налаштування EcoFeed і конфігурацію OpenPnP. Для Simple перераховує точки. Дозвіл подачі залишається таким, як у формі.";
   case "Перечитати" -> "Замінює незбережені поля EcoFeed значеннями з диска.";
   case "Довідка UA" -> "Відкриває український посібник з налаштування та діагностики.";
   default -> throw new IllegalArgumentException(name);
  };
 }
 void describe(JComponent c,String name,String message){
  Runnable update=()->description.setText(name+"  •  "+message);
  c.addMouseListener(new java.awt.event.MouseAdapter(){public void mouseEntered(java.awt.event.MouseEvent e){update.run();}});
  c.addFocusListener(new java.awt.event.FocusAdapter(){public void focusGained(java.awt.event.FocusEvent e){update.run();}});
 }
 void button(JPanel p,String s,Work work){
  JButton b=new JButton(s);describe(b,s,explain(s));
  ControlIcons.Kind icon=switch(s){
   case "Pin Check • нижня камера" -> ControlIcons.Kind.PIN;
   case "1. Мітка камерою" -> ControlIcons.Kind.CAMERA_MARK;
   case "2. Штифт на мітці" -> ControlIcons.Kind.PIN_MARK;
   case "Симуляція протяжки" -> ControlIcons.Kind.SIMULATE;
   case "Тестова подача" -> ControlIcons.Kind.FEED;
   case "Тестова протяжка" -> ControlIcons.Kind.STROKE;
   case "Калібрована подача" -> ControlIcons.Kind.STROKE;
   case "Забір без протяжки" -> ControlIcons.Kind.PICK;
   case "Стан" -> ControlIcons.Kind.STATUS;
   case "Зняти STOP","Зняти блокування" -> ControlIcons.Kind.RESET;
   case "Перевірити блокування" -> ControlIcons.Kind.DIAG;
   default -> null;
  };
  if(icon!=null){b.setIcon(new ControlIcons(icon));b.setIconTextGap(8);b.setHorizontalAlignment(SwingConstants.LEFT);b.setToolTipText(explain(s));}
  if(s.startsWith("1. ")||s.startsWith("2. "))manualPin.add(b);
  b.addActionListener(e->{try{
   if(Boolean.TRUE.equals(p.getClientProperty("eco.test.actions")))message(s+" • перевірка…");
    if(!s.equals("Перевірити блокування")&&!s.equals("Стан")&&!s.equals("Симуляція протяжки")&&!s.equals("Зняти блокування")
      &&!s.equals("Навчити модель")&&!s.equals("Стан моделі")&&!s.equals("Відкрити каталог"))
    require(!Configuration.get().getMachine().isBusy(),"Машина зайнята");
   work.run();
  }catch(Exception x){fail(x);}});p.add(b);
 }
 void diagnose()throws Exception{
  message(f.blockingReport());
 }
 void clearStop()throws Exception{
  Path stop=f.dir().resolve("STOP");
  if(!Files.exists(stop)){message("STOP відсутній. Перевірте інші умови кнопкою «Перевірити блокування».");return;}
  String reason=Files.readString(stop);
  f.log("STOP cleared manually: "+reason);
  Files.delete(stop);
  message("STOP знято • попередня причина: "+reason+" • руху немає");
  diagnose();
 }
 void test(boolean stroke)throws Exception{test(stroke,false);}
 void test(boolean stroke,boolean pick)throws Exception{
  require(Configuration.get().getMachine().isEnabled()&&Configuration.get().getMachine().isHomed(),"Увімкніть станок і виконайте Home");
  Properties ui=current();
  Object selected=motionTool.getSelectedItem();
  var controls=org.openpnp.gui.MainFrame.get().getMachineControls();
  org.openpnp.spi.HeadMountable tool;
  if(pick)tool=controls.getSelectedNozzle();
  else if(!stroke)tool=controls.getSelectedNozzle();
  else if(N1_TOOL.equals(selected))tool=f.n1();
  else if(selected instanceof Actuator a)tool=a;
  else throw new Exception("Виберіть інструмент у Push-Pull Motion");
  require(tool!=null,"Виберіть інструмент");
  controls.setSelectedTool(tool);
  require(!testing,"Тест уже виконується");
  testing=true;
  Properties saved=f.settings();
  message((pick?"Забір без протяжки":stroke?"Тестова протяжка":"Тестова подача")+" • "+tool.getName()+" • "+(!pick&&!stroke?"протяжка, забір і перевірки Vision…":"рух за записаними координатами…"));
  try{
   ToolGuard.submit((UiUtils.Thrunnable)()->{
    try{
     if(pick){
      f.manualPick();
      message("Команда забору виконана. Звірте утримання деталі на вибраному соплі.");
      return;
     }
     if(!stroke){
      boolean vacuumChecked=f.testFeedAndPick((Nozzle)tool,saved);
      message(vacuumChecked?"Тестова подача й забір виконані • вакуум підтвердив утримання."
       :"Тестова подача й забір виконані • перевірку вакууму вимкнено. Перевірте утримання вручну.");return;
     }
     f.manualStroke(ui,selected);
     message("Тестову протяжку виконано • без Vision, навчання та вакууму.");
    }catch(Exception ex){message("Тест завершено • "+ex.getMessage());}
   },()->testing=false,error->message("Помилка тесту • "+error.getMessage()));
  }catch(Exception ex){testing=false;throw ex;}
 }
 void task(Work w){ToolGuard.submit((UiUtils.Thrunnable)w::run);}
 void calibratedTest()throws Exception{
  var machine=Configuration.get().getMachine();
  require(machine.isEnabled()&&machine.isHomed()&&!testing,"Увімкніть станок, виконайте Home та дочекайтеся завершення тесту");
  Properties saved=f.settings(),ui=current();
  for(String key:new String[]{"distance","strokeTrim","feedZ","direction","hole","speed","pinX","pinY","useN1","maxShift"})
   require(Objects.equals(ui.getProperty(key),saved.getProperty(key)),"Спочатку збережіть зміни траєкторії.");
  require(!toolChosen,"Спочатку збережіть вибір інструмента.");
  var controls=org.openpnp.gui.MainFrame.get().getMachineControls();
  Nozzle nozzle=on(saved,"useN1")?f.n1():controls.getSelectedNozzle();
  require(nozzle!=null,"Виберіть сопло для тесту.");
  require(on(saved,"useN1")||f.getActuator()!=null,"Виберіть актуатор протяжки.");
  controls.setSelectedTool(on(saved,"useN1")?nozzle:f.getActuator());
  var result=new java.util.concurrent.atomic.AtomicReference<EcoFeed.StrokeMeasurement>();
  testing=true;message("Калібрована подача • вимірювання отворів до і після однієї протяжки…");
  try{
   ToolGuard.submit((UiUtils.Thrunnable)()->result.set(f.calibratedStroke(nozzle,saved)),()->{
    testing=false;
    var r=result.get();if(r==null)return;
    SwingUtilities.invokeLater(()->{
     String[][] rows={
      {"Команда",String.format(Locale.US,"%.3f мм",r.commanded())},
      {"Оцінена протяжка",String.format(Locale.US,"%.3f мм",r.measured())},
      {"Похибка",String.format(Locale.US,"%+.3f мм",r.error())},
      {"Поперечне зміщення",String.format(Locale.US,"%.3f мм",r.lateral())},
      {"Поточна поправка",String.format(Locale.US,"%+.3f мм",r.oldTrim())},
      {"Нова поправка",String.format(Locale.US,"%+.3f мм",r.suggested())},
      {"Нова команда",String.format(Locale.US,"%.3f мм",r.commanded()-r.oldTrim()+r.suggested())}
     };
     JTable table=new JTable(rows,new String[]{"Параметр","Значення"});
     table.setEnabled(false);table.setRowHeight(25);
     JPanel report=new JPanel(new BorderLayout(0,8));
     report.add(new JLabel("Оцінка за фазою отворів для одного кроку. Зберегти поправку?"),BorderLayout.NORTH);
     report.add(new JScrollPane(table),BorderLayout.CENTER);
     message(String.format(Locale.US,"Калібрована подача • похибка %+.3f мм • рекомендована поправка %+.3f мм",r.error(),r.suggested()));
     int answer=JOptionPane.showOptionDialog(uiParent(),report,"Калібрована подача",JOptionPane.DEFAULT_OPTION,
      JOptionPane.QUESTION_MESSAGE,null,new String[]{"Зберегти поправку","Скасувати"},"Скасувати");
     if(answer!=0)return;
     try{
      require(f.settings().equals(saved)&&current().equals(ui)&&!toolChosen&&!machine.isBusy(),
       "Параметри змінилися. Повторіть калібрування.");
      Properties updated=new Properties();updated.putAll(saved);
      updated.setProperty("strokeTrim",String.format(Locale.US,"%.3f",r.suggested()));
      visionLimits(updated);
      try{f.applyPath(updated,f.path(updated));Configuration.get().save();f.store(updated);}
      catch(Exception ex){try{f.applyPath(saved,f.path(saved));Configuration.get().save();f.store(saved);}catch(Exception rollback){ex.addSuppressed(rollback);}throw ex;}
      ((JTextField)inputs[22]).setText(updated.getProperty("strokeTrim"));
      message("Поправку каліброваної протяжки збережено • "+updated.getProperty("strokeTrim")+" мм");
     }catch(Exception ex){fail(ex);}
    });
   },error->message("Калібрована подача • "+error.getMessage()));
  }catch(Exception ex){testing=false;throw ex;}
 }
 void set(Properties p){
  newFeeder.setSelected(on(p,"newFeeder"));
  try{pocketCount.setValue(count(p,"newPockets",1,16));}catch(Exception ex){pocketCount.setValue(4);}
  for(int i=0;i<KEYS.length;i++){
   if(KEYS[i]==null)continue;
   String v=p.getProperty(KEYS[i]);
   if(inputs[i] instanceof JCheckBox b)b.setSelected(i>=14&&i<=16||Boolean.parseBoolean(v));
   else if(inputs[i] instanceof JComboBox<?> b)b.setSelectedIndex(Integer.parseInt(v));
   else ((JTextField)inputs[i]).setText(v);
  }
  simple.setSelected(true);
  loadingTool=true;
  try{motionTool.setSelectedItem(on(p,"useN1")?N1_TOOL:f.getActuator()!=null?f.getActuator():NO_TOOL);}
  finally{loadingTool=false;toolChosen=false;}
 }
 Properties current(){
  Properties p=new Properties();
  p.setProperty("newFeeder",Boolean.toString(newFeeder.isSelected()));
  p.setProperty("newPockets",pocketCount.getValue().toString());
  for(int i=0;i<KEYS.length;i++){
   if(KEYS[i]==null)continue;
   JComponent c=inputs[i];
   p.setProperty(KEYS[i],c instanceof JCheckBox b?""+b.isSelected():c instanceof JComboBox<?> b?""+b.getSelectedIndex():((JTextField)c).getText().trim());
  }return p;
 }
 JPanel section(String title,int... ids){
  JPanel box=new JPanel(new BorderLayout(6,6)),grid=new JPanel(),buttons=new JPanel(new GridLayout(0,2,6,2));
  grid.setLayout(new BoxLayout(grid,BoxLayout.Y_AXIS));
  for(int i:ids){
   inputs[i]=i==2?new JComboBox<String>(DIR):i>=14&&i<=20?new JCheckBox():new JTextField(10);
   JLabel label=fieldLabels[i]=new JLabel(TITLES[i]+"  ⓘ");
   if(ids.length>0&&ids[0]==0&&i<5){
    MotionIcons.Kind[] icons={MotionIcons.Kind.DISTANCE,MotionIcons.Kind.Z,MotionIcons.Kind.DIRECTION,MotionIcons.Kind.HOLE,MotionIcons.Kind.SPEED};
    label.setIcon(new MotionIcons(icons[i],()->{
     if(i==2&&inputs[2] instanceof JComboBox<?> b)return b.getSelectedIndex();
     if(i==3&&inputs[3] instanceof JTextField t)try{return Integer.parseInt(t.getText().trim());}catch(NumberFormatException ignored){}
     return 0;
    }));
    label.setIconTextGap(8);
   }
   if(ids.length>0&&ids[0]==8){
    label.setIcon(new VisionIcons(VisionIcons.field(i)));label.setIconTextGap(8);
   }
   if(ids.length>0&&ids[0]==5){
    label.setIcon(i==7?new ControlIcons(ControlIcons.Kind.PIN):new MotionIcons(MotionIcons.Kind.DISTANCE));
    label.setIconTextGap(8);
   }
   String tip="<html><body style='width:270px'><b>"+TITLES[i]+"</b><br>"+TIPS[i]+"</body></html>";
   describe(label,TITLES[i],TIPS[i]);describe(inputs[i],TITLES[i],TIPS[i]);label.setLabelFor(inputs[i]);label.setToolTipText(tip);inputs[i].setToolTipText(tip);
   JPanel row=new JPanel(new GridLayout(1,2,6,2));row.add(label);row.add(inputs[i]);
   row.setMaximumSize(new Dimension(Integer.MAX_VALUE,row.getPreferredSize().height));grid.add(row);
  }
  if(ids.length>0&&ids[0]==0){
   JPanel preview=new JPanel(new BorderLayout(0,4));
   preview.add(zPreview,BorderLayout.NORTH);preview.add(MotionIcons.guide(),BorderLayout.CENTER);
   box.add(preview,BorderLayout.CENTER);
   ((JComboBox<?>)inputs[2]).addActionListener(e->fieldLabels[2].repaint());
   ((JTextField)inputs[3]).getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
    public void insertUpdate(javax.swing.event.DocumentEvent e){fieldLabels[3].repaint();}
    public void removeUpdate(javax.swing.event.DocumentEvent e){fieldLabels[3].repaint();}
    public void changedUpdate(javax.swing.event.DocumentEvent e){fieldLabels[3].repaint();}
   });
  }
  box.setBorder(BorderFactory.createEmptyBorder(4,10,4,10));box.add(grid,BorderLayout.NORTH);box.add(buttons,BorderLayout.SOUTH);
  JPanel frame=new JPanel(new BorderLayout());frame.add(box,BorderLayout.NORTH);tabs.addTab(title,new JScrollPane(frame));return buttons;
 }
 void showImage(BufferedImage im,String text){
  double s=Math.min(700./im.getWidth(),420./im.getHeight());
  ImageIcon icon=new ImageIcon(im.getScaledInstance((int)(s*im.getWidth()),(int)(s*im.getHeight()),Image.SCALE_SMOOTH));
  SwingUtilities.invokeLater(()->{JPanel p=new JPanel(new BorderLayout());p.add(new JLabel(icon));p.add(new JLabel(text),BorderLayout.SOUTH);JOptionPane.showMessageDialog(this,p,"EcoFeed",JOptionPane.PLAIN_MESSAGE);});
 }
 // Manual Vision actions capture the current camera centre without calibration or motion.
 void pocketCurrent(String type)throws Exception{
  Properties p=current();
  task(()->{
   if(type!=null)PocketOverlay.flash(f.getCamera(),num(p,"roiX"),num(p,"roiY"));
   BufferedImage img=f.pocketAt(p,null);
   if(type==null){
    int state=f.inspectFrame(p,img,true);
    showImage(img,status(state)+" • "+f.pocketReason);
   }else{
    f.trainPocket(img,type);
    message("Додано приклад • "+(type.equals("empty")?"порожня кишеня":"кишеня з деталлю"));
    SwingUtilities.invokeLater(this::refreshModelStatus);
   }
  });
 }
 void pin()throws Exception{
  Properties p=current();
  java.util.List<Camera> cams=Configuration.get().getMachine().getCameras().stream()
   .filter(c->c.getLooking()==Camera.Looking.Up).toList();
  require(!cams.isEmpty(),"Немає нижньої камери, спрямованої вгору");
  Camera cam=(Camera)JOptionPane.showInputDialog(this,"Виберіть нижню камеру. Штифт має бути в кадрі.","Pin Check",3,null,cams.toArray(),cams.get(0));
  if(cam==null)return;
  task(()->{
   boolean nozzle=on(p,"useN1");
   require(cam.getLooking()==Camera.Looking.Up,"Виберіть камеру, спрямовану вгору");
   if(nozzle){
    Location tool=mm(f.n1().getLocation()),center=mm(cam.getLocation());
    if(Math.hypot(tool.getX()-center.getX(),tool.getY()-center.getY())>2){
     info("N1 поза центром нижньої камери "+cam.getName()+".\nN1   "+fmt(tool)+"\nКамера   "+fmt(center)+"\nPin Check не переміщує голову. Для перевірки перфорації використайте Auto Setup над стрічкою.");
     return;
    }
    require(f.n1().getPart()==null&&f.n1().getNozzleTip()!=null,"Потрібен установлений наконечник N1 без деталі");
   }
   Location u=mm(cam.getUnitsPerPixelAtZ());double sx=Math.abs(u.getX()),sy=Math.abs(u.getY());
   require(sx>0&&sy>0,"Перевірте масштаб нижньої камери");
   BufferedImage img=cam.lightSettleAndCapture();f.snapshot(img,"pin-check");
   var list=Optics.pinCandidates(img,sx,sy);
   Graphics2D g=img.createGraphics();g.setStroke(new BasicStroke(2));g.setColor(Color.YELLOW);
   int x=img.getWidth()/2,y=img.getHeight()/2;g.drawLine(x-12,y,x+12,y);g.drawLine(x,y-12,x,y+12);
   g.setColor(Color.CYAN);
   for(var d:list)g.drawOval((int)(d.x()-d.diameter()/sx/2),(int)(d.y()-d.diameter()/sy/2),(int)(d.diameter()/sx),(int)(d.diameter()/sy));
   g.dispose();
   if(list.size()!=1){
    showImage(img,list.isEmpty()?"Контур не знайдено. Звірте фокус і світло. Кадр у pin-check.png":"Кілька контурів. Центруйте один кінчик. Кадр у pin-check.png");return;
   }
   var dot=list.get(0);Location delta=mm(VisionUtils.getPixelLocation(cam,dot.x(),dot.y()).subtract(cam.getLocation()));
   String result=String.format(Locale.US,"Контур ≈ %.2f мм. Звірте, що це кінчик, а не отвір. ",dot.diameter());
   showImage(img,result+String.format(Locale.US,"ΔX %+.3f   ΔY %+.3f мм",delta.getX(),delta.getY()));
  });
 }
 void saveUI()throws Exception{
  Properties p=current();count(p,"limit",1,5);count(p,"confidence",1,100);count(p,"interval",1,99999);
  num(p,"feedZ");
  require(num(p,"roiX")>0&&num(p,"roiY")>0&&num(p,"maxShift")>0,"Розмір та ліміт мають бути додатними");
  visionLimits(p);
  require(!on(p,"auto")||on(p,"check"),"Автоподача потребує перевірки перед забором");
  Properties old=f.settings();p.setProperty("ocr",old.getProperty("ocr"));
  VisionLabels labels=VisionLabels.findLabels(group());
  boolean labelChanged=labels!=null&&labels.changed();
  if(labelChanged)labels.validateFields();
  if(on(p,"armed")&&on(p,"useN1")){
   String tip=old.getProperty("n1Tip","");
   if(!on(old,"armed")||!on(old,"useN1")||tip.isEmpty()){
    try{if(f.n1().getNozzleTip()!=null)tip=f.n1().getNozzleTip().getId();}catch(Exception ignored){}
   }
   p.setProperty("n1Tip",tip);
  }
  var siblings=wizards();
  for(var w:siblings)if(VisionLabels.hasEdits(w)){
   var validate=org.openpnp.gui.support.AbstractConfigurationWizard.class.getDeclaredMethod("validateInput");
   validate.setAccessible(true);validate.invoke(w);
   var write=org.openpnp.gui.support.AbstractConfigurationWizard.class.getDeclaredMethod("saveToModel");
   write.setAccessible(true);write.invoke(w);
  }
  Object selected=motionTool.getSelectedItem();
  require(N1_TOOL.equals(selected)||selected instanceof Actuator,"Оберіть один актуатор або N1 у Push-Pull Motion");
  require(f.getActuator2()==null||f.getActuator2()==f.getActuator()||toolChosen,"Старий профіль має другий привід. Виберіть один інструмент у Push-Pull Motion і збережіть.");
  f.setActuator(N1_TOOL.equals(selected)?null:(Actuator)selected);f.setActuator2(null);
  boolean calculate=true;
  p.setProperty("simpleMode",""+(calculate&&!on(p,"useN1")));
  if(calculate)f.applyPath(p,f.path(p));
  if(labelChanged){labels.persist();p.setProperty("ocr",Boolean.toString(labels.beforeJob.isSelected()));}
  Configuration.get().save();
  f.store(p);
  if(labelChanged)labels.load();
  updateZ();
  toolChosen=false;
  if(!on(old,"armed")&&on(p,"armed")){
   Path stop=f.dir().resolve("STOP");
   if(Files.exists(stop)){
    String reason=Files.readString(stop);
    f.log("STOP cleared by enabling feed: "+reason);
    Files.delete(stop);message("STOP знято при дозволі подачі • попередня причина: "+reason);
   }
  }
  for(var w:siblings)VisionLabels.reloadWizard(w);
  message("Збережено • "+f.getName()+(calculate?" • точки Simple оновлено":" • траєкторія Push-Pull")+
   (Files.exists(f.dir().resolve("STOP"))?" • STOP":on(p,"armed")?" • подача дозволена":" • подача вимкнена"));
 }
 void reloadUI()throws Exception{
  for(var w:wizards())VisionLabels.reloadWizard(w);
  var labels=VisionLabels.findLabels(group());if(labels!=null)labels.load();
  set(f.settings());message("Поля перечитано зі збережених налаштувань.");
 }
 void afterClone(Properties pending,Object pendingTool,boolean toolChanged,Map<String,Boolean> flags)throws Exception{
  Properties merged=f.settings();
  Set<String> replaced=CloneFiles.selectedKeys(flags);
  for(String k:KEYS)if(k!=null&&!replaced.contains(k)&&!k.equals("armed"))merged.setProperty(k,pending.getProperty(k));
  merged.setProperty("armed","false");set(merged);
  if(!CloneFiles.flag(flags,"Clone Push-Pull Settings?")){
   motionTool.setSelectedItem(pendingTool);toolChosen=toolChanged;
  }
 }
 Location mark;
 void calibrate(boolean first)throws Exception{
  require(on(current(),"useN1")||f.getActuator()!=null,"Оберіть актуатор штифта або N1");
  if(first){mark=mm(f.getCamera().getLocation());info("Центр мітки "+fmt(mark)+"\nВручну сумістіть кінчик штифта з тією ж міткою на безпечній висоті.");return;}
  require(mark!=null,"Спочатку запам’ятайте мітку");
  Location offset=mm(on(current(),"useN1")?f.n1().getLocation():f.getActuator().getLocation()).subtract(mark);
  if(ask("Залишкова поправка в координатах актуатора\n"+fmt(offset)+"\nПеренести тільки X/Y у форму?")){
   ((JTextField)inputs[5]).setText(Double.toString(offset.getX()));((JTextField)inputs[6]).setText(Double.toString(offset.getY()));mark=null;
  }
 }
 void health()throws Exception{
  Path path=f.dir().resolve("events.log");long pick=0,moves=0,errors=0,empty=0;
  if(Files.exists(path))try(var reader=Files.newBufferedReader(path)){
   for(String s;(s=reader.readLine())!=null;){if(s.contains(" pick;"))pick++;if(s.contains(" advance "))moves++;if(s.contains(" STOP ")||s.contains(" TEST_WARNING "))errors++;if(s.endsWith(" Порожньо"))empty++;}
  }
  info("Заборів: "+pick+"\nВикликів подачі: "+moves+"\nПорожніх кадрів: "+empty+"\nПопереджень і блокувань: "+errors);
 }

 Dashboard(EcoFeed feeder){
  super(new BorderLayout(6,6));f=feeder;add(note,BorderLayout.NORTH);add(tabs);
  inputs[18]=new JCheckBox();inputs[18].setToolTipText("Перевірка етикетки налаштовується у Configuration → Vision.");
  inputs[20]=new JCheckBox();
  inputs[20].setToolTipText("Режим інструмента визначається вибором у Push-Pull Motion.");
  inputs[12]=new JTextField(10);
  fieldLabels[12]=new JLabel("Макс. зміщення XY, мм  ⓘ",new VisionIcons(VisionIcons.Kind.SHIFT),SwingConstants.LEFT);
  fieldLabels[12].setLabelFor(inputs[12]);
  describe(fieldLabels[12],TITLES[12],TIPS[12]);describe(inputs[12],TITLES[12],TIPS[12]);
  inputs[12].setToolTipText("Максимальна довжина поправки XY після пошуку отворів, у мм. Збережіть після зміни.");
  for(int i=21;i<=21;i++){
   inputs[i]=new JTextField(10);
   fieldLabels[i]=new JLabel(TITLES[i]+"  ⓘ",new VisionIcons(VisionIcons.Kind.SHIFT),SwingConstants.LEFT);
   fieldLabels[i].setLabelFor(inputs[i]);
   describe(fieldLabels[i],TITLES[i],TIPS[i]);describe(inputs[i],TITLES[i],TIPS[i]);
   inputs[i].setToolTipText(TIPS[i]);fieldLabels[i].setToolTipText(TIPS[i]);
  }
  JPanel motion=section("Push-Pull Motion",0,1,2,3,4,22);
  initMotionTool();
  JPanel toolRow=new JPanel(new GridLayout(1,2,6,2));
  toolRow.add(new JLabel("Інструмент протяжки",new MotionIcons(MotionIcons.Kind.TOOL),SwingConstants.LEFT));toolRow.add(motionTool);
  toolRow.setMaximumSize(new Dimension(Integer.MAX_VALUE,toolRow.getPreferredSize().height));
  inputs[0].getParent().getParent().add(toolRow,0);
  inputs[13]=new JTextField(10);
  inputs[13].setToolTipText("Період калібрування отворів. EcoFeed прив’язується перед кожною подачею.");
  JPanel vision=section("Vision • кишеня",8,9,10,11,14,15,16,17);
  fieldLabels[11].getParent().setVisible(false);
  for(int i=14;i<=16;i++){
   ((JCheckBox)inputs[i]).setSelected(true);inputs[i].setEnabled(false);
   inputs[i].setToolTipText("Обов’язкова перевірка робочого циклу й тестової подачі.");
  }
  JPanel visionActions=new JPanel(new GridLayout(0,1,4,6));
  vision.setLayout(new BorderLayout());
  JPanel training=new JPanel(new GridLayout(1,2,6,4));
  training.setBorder(BorderFactory.createTitledBorder("1. Збір прикладів • поточний центр"));
  button(training,"Навчити • порожньо",()->pocketCurrent("empty"));
  button(training,"Навчити • деталь",()->pocketCurrent("full"));
  VisionIcons.pocketButtons(training);
  JPanel fitting=new JPanel(new BorderLayout(4,4)),fitButtons=new JPanel(new GridLayout(1,2,6,4));
  fitting.setBorder(BorderFactory.createTitledBorder("2. Навчання моделі"));
  button(fitButtons,"Навчити модель",()->{
   Properties p=current();
   fitModel(p,fitButtons);
  });
  button(fitButtons,"Стан моделі",this::refreshModelStatus);
  modelStatus.setEditable(false);modelStatus.setLineWrap(true);modelStatus.setWrapStyleWord(true);
  modelStatus.setFont(new Font("Segoe UI",Font.PLAIN,16));modelStatus.setMargin(new Insets(5,8,5,8));
  fitting.add(fitButtons,BorderLayout.NORTH);fitting.add(modelStatus,BorderLayout.CENTER);
  refreshModelStatus();
  JPanel checking=new JPanel(new BorderLayout(4,4));
  checking.setBorder(BorderFactory.createTitledBorder("3. Перевірка • поточний центр"));
  JPanel checkButtons=new JPanel(new GridLayout(1,2,6,4));
  button(checkButtons,"Розпізнати кадр",()->pocketCurrent(null));
  JCheckBox diagnostics=new JCheckBox("Діагностика області");
  checkButtons.add(diagnostics);
  JPanel debugButtons=new JPanel(new GridLayout(1,1));
  button(debugButtons,"Показати контури",()->{
   Properties p=current();
   task(()->{
    BufferedImage raw=f.pocketAt(p,null),edges=PocketVision.edgePreview(raw);
    BufferedImage both=new BufferedImage(raw.getWidth()*2,raw.getHeight(),BufferedImage.TYPE_INT_RGB);
    Graphics2D g=both.createGraphics();g.drawImage(raw,0,0,null);g.drawImage(edges,raw.getWidth(),0,null);g.dispose();
    showImage(both,"Ліворуч — центральна область кадру. Праворуч — локальні контури.");
   });
  });
  debugButtons.setVisible(false);
  diagnostics.addActionListener(e->{debugButtons.setVisible(diagnostics.isSelected());checking.revalidate();});
  checking.add(checkButtons,BorderLayout.NORTH);checking.add(debugButtons,BorderLayout.CENTER);
  VisionIcons.pocketButtons(checkButtons);
  JPanel management=new JPanel(new GridLayout(0,2,6,4));
  management.setBorder(BorderFactory.createTitledBorder("4. Керування"));
  button(management,"Відкрити каталог",()->{
   Path folder=f.trainingFolder();
   if(java.awt.Desktop.isDesktopSupported()&&java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN))
    java.awt.Desktop.getDesktop().open(folder.toFile());
   else new ProcessBuilder("explorer.exe",folder.toString()).start();
   refreshModelStatus();
  });
  ((JButton)management.getComponent(0)).setIcon(UIManager.getIcon("FileView.directoryIcon"));
  button(management,"Очистити навчання",()->{
   if(ask("Перенести всі приклади навчання у резервну папку?")){
    f.resetTraining();refreshModelStatus();message("Навчання очищено. Додайте приклади обох станів.");
   }
  });
  button(management,"Перевірити останній забір",()->{
   if(!f.hasPendingPick()){message("Немає непідтвердженого забору.");return;}
   task(()->{f.recheckLastPick(f.settings());message("Останню кишеню підтверджено як порожню.");});
  });
  visionActions.add(training);visionActions.add(fitting);visionActions.add(checking);visionActions.add(management);
  JPanel offset=new JPanel(new GridLayout(1,1));
  button(offset,"Поправка Vision",()->info(fmt(f.getVisionOffset())));
  VisionIcons.pocketButtons(offset);
  visionActions.add(offset);vision.add(visionActions,BorderLayout.CENTER);
  JPanel pin=section("Штифт",5,6);
  button(pin,"Pin Check • нижня камера",this::pin);
  button(pin,"1. Мітка камерою",()->calibrate(true));button(pin,"2. Штифт на мітці",()->calibrate(false));
  button(pin,"Перевірити блокування",this::diagnose);
  button(pin,"Зняти блокування",this::clearStop);
  JPanel tests=section("Тести");
  tests.putClientProperty("eco.test.actions",Boolean.TRUE);
  button(tests,"Симуляція протяжки",this::simulate);
  tests.getComponent(0).setForeground(new Color(0,110,84));
  button(tests,"Тестова подача",()->test(false));button(tests,"Тестова протяжка",()->test(true));
  button(tests,"Забір без протяжки",()->test(false,true));
  for(int i=1;i<4;i++){
   JButton b=(JButton)tests.getComponent(i);
   b.setText(b.getText()+(i==3?" • РУХ N1":" • РУХ"));b.setForeground(new Color(153,59,12));
  }
  button(tests,"Перевірити блокування",this::diagnose);
  button(tests,"Зняти блокування",this::clearStop);
  button(tests,"Калібрована подача",this::calibratedTest);
  JButton calibratedButton=(JButton)tests.getComponent(tests.getComponentCount()-1);
  calibratedButton.setText("Калібрована подача • РУХ");
  JPanel testBox=(JPanel)tests.getParent();
  testBox.remove(tests);
  JPanel testBody=new JPanel(new BorderLayout(0,6));testBody.add(tests,BorderLayout.NORTH);
  JPanel feedback=new JPanel(new BorderLayout(0,4));
  testStatus.setEditable(false);testStatus.setLineWrap(true);testStatus.setWrapStyleWord(true);
  testStatus.setFont(new Font("Segoe UI",Font.BOLD,16));testStatus.setBackground(new Color(18,46,55));
  testStatus.setForeground(new Color(218,249,240));testStatus.setMargin(new Insets(5,9,5,9));
  testStatus.setText("Оберіть тест. Результат і причини зупинки з’являться тут.");
  feedback.setBorder(BorderFactory.createTitledBorder("Результат тесту"));
  feedback.add(new JScrollPane(testStatus));feedback.add(simulationArea,BorderLayout.SOUTH);
  simulationArea.setVisible(false);testBody.add(feedback,BorderLayout.CENTER);
  testBox.add(testBody,BorderLayout.SOUTH);
  JPanel stats=section("Контроль",19);
  button(stats,"Статистика",this::health);
  button(stats,"Карта фідерів",()->MapView.map(this,f));
  button(stats,"Журнал і фото",()->{Files.createDirectories(f.dir());Desktop.getDesktop().open(f.dir().toFile());});
  button(stats,"Стан",this::diagnose);
  button(stats,"Зняти STOP",this::clearStop);
  tabs.addTab("Вакуум",new JScrollPane(new VacuumPanel(this)));
  tabs.addTab("Довідка",HelpView.panel());
  dock=new JPanel(new BorderLayout(0,3));add(dock,BorderLayout.SOUTH);
  description.setEditable(false);description.setLineWrap(true);description.setWrapStyleWord(true);description.setFocusable(false);
  description.setBackground(new Color(230,243,246));description.setForeground(new Color(21,57,68));description.setMargin(new Insets(4,8,4,8));
  description.setText("Наведіть курсор на кнопку або поле. У вкладці «Тести» зеленим позначено симуляцію, помаранчевим — реальний рух.");
  JPanel messages=new JPanel(new BorderLayout(0,2));
  description.setFont(new Font("Segoe UI",Font.PLAIN,17));
  console.setEditable(false);console.setLineWrap(true);console.setWrapStyleWord(true);
  console.setFont(new Font("Segoe UI",Font.BOLD,20));console.setBackground(new Color(18,46,55));console.setForeground(new Color(218,249,240));console.setMargin(new Insets(4,10,4,10));
  messages.add(new JScrollPane(description),BorderLayout.NORTH);messages.add(new JScrollPane(console));
  dock.add(messages,BorderLayout.CENTER);
  message("Реальні тести запускаються одразу. Симуляція не рухає станок.");
  JPanel footer=new JPanel();dock.add(footer,BorderLayout.SOUTH);
  ((JCheckBox)inputs[20]).addItemListener(e->{boolean n1=((JCheckBox)inputs[20]).isSelected();
   simple.setSelected(true);
   for(var b:manualPin)b.setEnabled(!n1);
   for(int i=5;i<=6;i++){inputs[i].setEnabled(!n1);fieldLabels[i].getParent().setVisible(!n1);}
   updateZ();
   note.setText(n1?"N1 • координати отвору для сопла. Поправки штифта X/Y не застосовуються.":"EcoFeed • Прив’язка до перфорації");});
  button(footer,"Зберегти",this::saveUI);button(footer,"Перечитати",this::reloadUI);
  button(footer,"Довідка UA",()->Desktop.getDesktop().browse(Path.of(System.getProperty("eco.home"),"Help-UA.html").toUri()));
  try{set(f.settings());watchZ();}catch(Exception ex){note.setText(ex.toString());}
 }
}


