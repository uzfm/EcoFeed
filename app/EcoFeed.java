package eco;
import org.openpnp.machine.reference.feeder.ReferencePushPullFeeder;
import org.openpnp.model.*;
import org.openpnp.spi.*;
import org.openpnp.util.*;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import static org.openpnp.model.LengthUnit.Millimeters;
import static java.lang.Math.*;

public class EcoFeed extends ReferencePushPullFeeder {
 static final String[] DIR={"Right","Left","Forward −Y","Back +Y"};
 static final String[] KEYS={"distance","feedZ","direction","hole","speed","pinX","pinY",null,"roiX","roiY","confidence","limit","maxShift","interval","check","auto","after","post","ocr","armed","useN1","strokeLimit","strokeTrim"};
 static final String[] DEF={"4","","0","1","20","0","0","","1.8","1.2","85","1","0.35","1","false","false","true","false","false","false","false","0.3","0"};
 static final String[] TITLES={"Крок стрічки, мм","Z подачі, мм","Напрямок","Отвір 1 або 2","Швидкість, %","Поправка X, мм","Поправка Y, мм","","Ширина області пошуку, мм","Висота області пошуку, мм","Чутливість детекції, %","Ліміт порожніх подач","Макс. зміщення XY, мм","Калібрувати через N","Перевіряти перед забором","Подавати, якщо порожньо","Перевіряти після подачі","Перевіряти після забору","Звіряти OCR перед Job","Дозволити робочу подачу","Сопло N1 як штифт","Макс. поправка протяжки, мм","Поправка каліброваної протяжки, мм"};
 static final Set<String> GLOBAL=Set.of("pinX","pinY");
 static Path root(){return Configuration.get().getConfigurationDirectory().toPath().resolve("EcoFeed");}
 Path dir(){return root().resolve(getId());}
 static Properties load(Path file)throws Exception{
  Properties p=new Properties();
  if(Files.exists(file))try(InputStream in=Files.newInputStream(file)){p.load(in);}
  return p;
 }
 static synchronized void save(Path file,Properties p)throws Exception{
  Files.createDirectories(file.getParent());
  Path tmp=Files.createTempFile(file.getParent(),"eco",".tmp");
  try(OutputStream out=Files.newOutputStream(tmp)){p.store(out,"EcoFeed");}
  if(Files.exists(file))Files.copy(file,file.resolveSibling(file.getFileName()+".bak"),StandardCopyOption.REPLACE_EXISTING);
  Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
 }
 Properties settings()throws Exception{
  Properties p=new Properties();
  for(int i=0;i<KEYS.length;i++)if(KEYS[i]!=null)p.setProperty(KEYS[i],DEF[i]);
  p.setProperty("template",Boolean.toString(super.isUsedAsTemplate()));
  p.setProperty("newFeeder","false");p.setProperty("newPockets","4");
  p.putAll(load(dir().resolve("settings.ini")));
  p.putAll(load(root().resolve("pin.ini")));
  // Preserve the old working depth when loading a legacy profile.
  if(p.getProperty("feedZ","").isBlank())try{
   double z=num(p,"surface")-num(p,"depth")+(on(p,"useN1")?0:Double.parseDouble(p.getProperty("pinZ","0")));
   if(Double.isFinite(z))p.setProperty("feedZ",Double.toString(z));
  }catch(Exception ignored){}
  for(String key:Set.of("stock","low","surface","depth","clearance","pinZ","diameter"))p.remove(key);
  return p;
 }
 void store(Properties p)throws Exception{
  count(p,"newPockets",1,16);
  Properties pin=new Properties(),local=new Properties();
  // Retain the legacy correction until other feeders have been migrated.
  String legacyPinZ=load(root().resolve("pin.ini")).getProperty("pinZ");
  if(legacyPinZ!=null)pin.setProperty("pinZ",legacyPinZ);
  for(String key:KEYS)if(key!=null)(GLOBAL.contains(key)?pin:local).setProperty(key,p.getProperty(key));
  local.setProperty("simpleMode",p.getProperty("simpleMode","false"));
  local.setProperty("template",p.getProperty("template",settings().getProperty("template","false")));
  local.setProperty("newFeeder",p.getProperty("newFeeder","false"));
  local.setProperty("newPockets",p.getProperty("newPockets","4"));
  if(on(p,"useN1")&&on(p,"armed")){
   String tip=p.getProperty("n1Tip");
   require(tip!=null,"Підтвердьте наконечник N1");local.setProperty("n1Tip",tip);
  }
  super.setUsedAsTemplate(false);
  save(root().resolve("pin.ini"),pin);save(dir().resolve("settings.ini"),local);
  newTapeDrained=false;
  pendingPick=null;
  unconfirmedPick=null;
 }
 // Keep EcoFeed templates outside OpenPnP's shared PushPull template search.
 @Override public boolean isUsedAsTemplate(){return false;}
 @Override public void setUsedAsTemplate(boolean value){super.setUsedAsTemplate(false);}
 @Override public ReferencePushPullFeeder getTemplateFeeder(Part part){
  return EcoTemplates.sources(this,part).stream().findFirst().orElse(null);
 }
 boolean ecoTemplate()throws Exception{return on(settings(),"template");}
 void ecoTemplate(boolean value)throws Exception{
  Properties p=load(dir().resolve("settings.ini"));
  p.setProperty("template",Boolean.toString(value));
  super.setUsedAsTemplate(false);
  save(dir().resolve("settings.ini"),p);
 }
 static void require(boolean ok,String reason)throws Exception{if(!ok)throw new Exception("EcoFeed • "+reason);}
 static double num(Properties p,String k)throws Exception{
  String value=p.getProperty(k);
  double n;
  try{n=Double.parseDouble(value==null?"":value.trim().replace(',','.'));}
  catch(NumberFormatException ex){throw new Exception("EcoFeed • Некоректне число "+k+": "+value,ex);}
  require(Double.isFinite(n),"Некоректне число "+k+": "+value);return n;
 }
 static int count(Properties p,String k,int lo,int hi)throws Exception{
  double n=num(p,k);require(n==rint(n)&&n>=lo&&n<=hi,k+" ∉ "+lo+"…"+hi);return (int)n;
 }
 static boolean on(Properties p,String k){return Boolean.parseBoolean(p.getProperty(k));}
 static void visionLimits(Properties p)throws Exception{
  double pitch=num(p,"distance"),stroke=num(p,"strokeLimit"),shift=num(p,"maxShift");
  require(pitch>0,"У Push-Pull Motion задайте додатну довжину протяжки.");
  require(abs(num(p,"strokeTrim"))<pitch/2,"Поправка каліброваної протяжки має бути меншою за половину кроку.");
  require(stroke>=0&&stroke<pitch/2,String.format(Locale.US,
   "Vision → Макс. поправка протяжки: %.3f мм. Потрібно від 0 до %.3f мм, не включаючи верхню межу.",stroke,pitch/2));
  require(shift>0&&shift<2,String.format(Locale.US,
   "Vision → Макс. зміщення XY: %.3f мм. Потрібно більше 0 і менше 2 мм, щоб розрізняти сусідні отвори.",shift));
 }
 static Location mm(Location l){return l.convertToUnits(Millimeters);}
 static Location xyz(double x,double y,double z){return new Location(Millimeters,x,y,z,0);}
 static String fmt(Location p){p=mm(p);return String.format(Locale.US,"X %.3f   Y %.3f   Z %.3f",p.getX(),p.getY(),p.getZ());}
 static double pinCorrection(Properties p,String k)throws Exception{
  return on(p,"useN1")?0:num(p,k);
 }
 double safeZ(Properties p)throws Exception{
  var tool=on(p,"useN1")?n1():getActuator();
  require(tool!=null,"Оберіть інструмент для штатного Safe Z");
  Length safe=tool.getEffectiveSafeZ();require(safe!=null,"Налаштуйте штатний Safe Z інструмента");
  return safe.convertToUnits(Millimeters).getValue();
 }
 Location[] path(Properties p)throws Exception{return path(p,safeZ(p));}
 Location[] path(Properties p,double safe)throws Exception{
  return path(p,safe,false);
 }
 Location[] previewPath(Properties p)throws Exception{
  double safe;
  try{safe=safeZ(p);}catch(Exception ex){safe=num(p,"feedZ")+5;}
  if(safe<=num(p,"feedZ"))safe=num(p,"feedZ")+5;
  return path(p,safe,true);
 }
 Location[] path(Properties p,double safe,boolean preview)throws Exception{
  Location a=mm(getHole1Location()),b=mm(getHole2Location());
  double x=b.getX()-a.getX(),y=b.getY()-a.getY();
  require(a.isInitialized()&&b.isInitialized()&&hypot(x,y)>1,"Перевірте Hole 1/2");
  double angle=atan2(y,x);angle-=rint(angle/(PI/2))*PI/2;
  require(abs(angle)<toRadians(15),"Великий кут стрічки");
  int d=count(p,"direction",0,3);
  double phi=angle+new double[]{0,PI,-PI/2,PI/2}[d];
  require(abs(sin(phi-atan2(y,x)))<0.05,"Напрямок поперек стрічки");
  Location h=count(p,"hole",1,2)==1?a:b;
  double stroke=num(p,"distance")+num(p,"strokeTrim"),z=num(p,"feedZ");
  require(stroke>0&&Double.isFinite(safe)&&safe>z,"Перевірте Z подачі, Safe Z і крок");
  x=h.getX()+pinCorrection(p,"pinX");y=h.getY()+pinCorrection(p,"pinY");
  double u=x+stroke*cos(phi),v=y+stroke*sin(phi);
  return new Location[]{xyz(x,y,safe),xyz(x,y,z),xyz(u,v,z),xyz(u,v,safe)};
 }
 void applyPath(Properties p,Location[] q)throws Exception{
  double s=count(p,"speed",1,100)/100.;
  require(on(p,"useN1")||getActuator()!=null&&getActuator2()==null,"Простий режим потребує одного актуатора");
  require(abs(getPartPitch().convertToUnits(Millimeters).getValue()-num(p,"distance"))<.001,"Simple потребує однакових кроків деталі та подачі");
  setFeedStartLocation(q[0]);setFeedMid1Location(q[1]);setFeedMid2Location(q[2]);setFeedMid3Location(q[3]);setFeedEndLocation(q[3]);
  setIncludedPush1(true);setIncludedPush2(true);setIncludedPush3(false);setIncludedPushEnd(true);
  setIncludedPull3(false);setIncludedPull2(false);setIncludedPull1(false);setIncludedPull0(false);
  setAdditiveRotation(false);setFeedMultiplier(1);setFeedPitch(new Length(num(p,"distance"),Millimeters));
  setFeedOptions(FeedOptions.Normal);
  setFeedSpeedPush1(1);setFeedSpeedPush2(s);setFeedSpeedPushEnd(1);
  setCalibrateMotionX(true);setCalibrateMotionY(true);setCalibrationTrigger(CalibrationTrigger.OnEachTapeFeed);
  feedFeedback=null;resetCalibration();
 }
 static BufferedImage crop(BufferedImage img,double cx,double cy,int w,int h)throws Exception{
  int x=(int)round(cx-w*.5),y=(int)round(cy-h*.5);
  require(w>=8&&h>=8&&x>=0&&y>=0&&x+w<=img.getWidth()&&y+h<=img.getHeight(),"Кишеня поза кадром або надто мала");
  return img.getSubimage(x,y,w,h);
 }
 // Normalize physical ROI dimensions to a stable grid even when camera scale changes with Z.
 static int roiPixels(Properties p,String axis)throws Exception{
  double mm=num(p,axis);
  require(mm>0&&mm<=32,"Розмір області має бути більшим за 0 і не більшим за 32 мм");
  return max(18,(int)round(mm*64));
 }
 static BufferedImage resizeRoi(BufferedImage image,int w,int h){
  if(image.getWidth()==w&&image.getHeight()==h)return image;
  var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
  Graphics2D g=out.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  g.drawImage(image,0,0,w,h,null);g.dispose();return out;
 }
 static BufferedImage capturePocket(Camera cam,boolean manual)throws Exception{
  if(!manual)return cam.lightSettleAndCapture();
  // Keep the configured camera light on while collecting or inspecting manual samples.
  cam.actuateLightBeforeCapture();
  return cam.settleAndCapture();
 }
 static double error(BufferedImage a,BufferedImage b)throws Exception{
  int w=a.getWidth(),h=a.getHeight();
  require(b!=null&&b.getWidth()==w&&b.getHeight()==h,"Повторіть навчання обох еталонів");
  double sum=0;
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int u=a.getRGB(x,y),v=b.getRGB(x,y);
   for(int s=0;s<=16;s+=8)sum+=abs(((u>>s)&255)-((v>>s)&255));
  }
  return sum/(w*h*3.);
 }
 // Compare the distribution of the channel that best separates the two learned samples.
 // This fallback may confirm a textured component, never authorize an empty-pocket advance.
 static double[] histogram(BufferedImage img,int shift){
  double[] cdf=new double[256];
  int size=img.getWidth()*img.getHeight();
  for(int y=0;y<img.getHeight();y++)for(int x=0;x<img.getWidth();x++)cdf[(img.getRGB(x,y)>>shift)&255]++;
  for(int i=1;i<256;i++)cdf[i]+=cdf[i-1];
  for(int i=0;i<256;i++)cdf[i]/=size;
  return cdf;
 }
 static double distance(double[] a,double[] b){
  double sum=0;for(int i=0;i<256;i++)sum+=abs(a[i]-b[i]);return sum;
 }
 static boolean markedPart(BufferedImage img,BufferedImage empty,BufferedImage full,double min){
  double sep=0;int best=0;
  for(int shift=0;shift<=16;shift+=8){
   double delta=distance(histogram(full,shift),histogram(empty,shift));
   if(delta>sep){best=shift;sep=delta;}
  }
  if(sep<80)return false;
  double[] sample=histogram(img,best),yes=histogram(full,best),no=histogram(empty,best);
  double match=distance(sample,yes);
  return yes[100]>.40&&no[100]<.12&&sample[100]>.4&&sample[100]<.97
   &&yes[180]-yes[25]>.14&&sample[210]-sample[5]>.14
   &&match<sep*.3&&distance(sample,no)>sep*.68&&100*(1-match/255)>=min;
 }
 static int classify(BufferedImage img,BufferedImage empty,BufferedImage full,double min)throws Exception{
  double sep=error(empty,full),a=error(img,empty),b=error(img,full);
  if(sep<12)return -1;
  if(abs(a-b)<sep*.35||Math.min(a,b)>sep*.55||100*(1-Math.min(a,b)/255)<min)
   return b<a&&markedPart(img,empty,full,min)?1:-1;
  return a<b?0:1;
 }
 static String status(int s){return s==1?"Деталь":s==0?"Порожньо":"Невизначено";}
 BufferedImage pocket(Properties p,boolean move)throws Exception{
  if(move)assertCalibrated(false);
  Location pick=move?getPickLocation():null;
  if(move)require(pick!=null&&pick.isInitialized(),"Не задано точку забору");
  return pocketAt(p,pick);
 }
 BufferedImage pocketAt(Properties p,Location pick)throws Exception{
  return pocketAt(p,pick,null);
 }
 BufferedImage pocketAt(Properties p,Location pick,String diagnostic)throws Exception{
  Camera cam=getCamera();
  if(pick!=null){
   // The calibrated pick location is derived from the two sprocket holes.
   assertCalibrated(false);
   require(pick!=null&&pick.isInitialized(),"Детекція кишені: задайте координати та Z деталі");
   Location plane=pick.derive(null,null,null,cam.getLocation().getRotation());
   MovableUtils.moveToLocationAtSafeZ(cam,plane);
  }
  Location scale=mm(cam.getUnitsPerPixelAtZ());
  require(abs(scale.getX())>0&&abs(scale.getY())>0,"Детекція кишені: перевірте масштаб TopCam");
  int w=(int)round(num(p,"roiX")/abs(scale.getX())),h=(int)round(num(p,"roiY")/abs(scale.getY()));
  for(int attempt=0;attempt<3;attempt++){
   BufferedImage img=capturePocket(cam,pick==null);
   if(img!=null){
    if(diagnostic!=null){
     BufferedImage stable=new BufferedImage(img.getWidth(),img.getHeight(),BufferedImage.TYPE_INT_RGB);
     Graphics2D g=stable.createGraphics();g.drawImage(img,0,0,null);g.dispose();img=stable;
    }
    BufferedImage area=crop(img,img.getWidth()*.5,img.getHeight()*.5,w,h);
    // Keep the classified pixels independent of a reused camera buffer.
    BufferedImage roi=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
    Graphics2D copy=roi.createGraphics();copy.drawImage(area,0,0,null);copy.dispose();
    if(PocketPresence.hasTexture(roi)){
     if(diagnostic!=null)try{
      BufferedImage view=new BufferedImage(img.getWidth(),img.getHeight(),BufferedImage.TYPE_INT_RGB);
      Graphics2D g=view.createGraphics();g.drawImage(img,0,0,null);
      int x=(int)round(img.getWidth()*.5-w*.5),y=(int)round(img.getHeight()*.5-h*.5);
      g.setColor(Color.YELLOW);g.setStroke(new BasicStroke(3));g.drawRect(x,y,w,h);
      g.setFont(new Font("Segoe UI",Font.BOLD,18));g.setColor(Color.BLACK);g.fillRect(0,0,Math.min(view.getWidth(),480),48);
      g.setColor(Color.WHITE);g.drawString(diagnostic+" • "+java.time.LocalTime.now().withNano(0),8,18);
      if(pick!=null)g.drawString(fmt(pick),8,40);g.dispose();
      Files.createDirectories(dir());ImageIO.write(view,"jpg",dir().resolve(diagnostic+".jpg").toFile());
      log("Кадр "+diagnostic+" • ціль "+(pick==null?"поточна":fmt(pick))+" • камера "+fmt(cam.getLocation()));
     }catch(Exception ex){recordFailure("DIAGNOSTIC_IMAGE",ex);}
     return resizeRoi(roi,roiPixels(p,"roiX"),roiPixels(p,"roiY"));
    }
   }
   if(attempt<2)Thread.sleep(120);
  }
  throw new Exception("EcoFeed • Камера тричі повернула однорідну область кишені. Перевірте відео, фокус та освітлення.");
 }
 Path sample(String name){return dir().resolve(name+".png");}
 void snapshot(BufferedImage img,String name)throws Exception{Files.createDirectories(dir());ImageIO.write(img,"png",sample(name).toFile());}
 synchronized void trainPocket(BufferedImage image,String kind)throws Exception{
  require(kind.equals("empty")||kind.equals("full"),"Невідомий тип еталона");
  Path folder=dir().resolve("pocket-training").resolve(kind);Files.createDirectories(folder);
  ImageIO.write(image,"png",folder.resolve(System.currentTimeMillis()+"-"+UUID.randomUUID()+".png").toFile());
  snapshot(image,kind);
  Files.writeString(dir().resolve("pocket-model.dirty"),"Samples changed");
  visionModel=null;
  log("Навчальний приклад • "+(kind.equals("empty")?"порожня кишеня":"кишеня з деталлю"));
 }
 java.util.List<BufferedImage> trainingSamples(String kind)throws Exception{
  Path folder=dir().resolve("pocket-training").resolve(kind);
  java.util.List<BufferedImage> images=new ArrayList<>();
  if(Files.isDirectory(folder))try(var paths=Files.list(folder)){
   for(Path file:paths.filter(v->v.getFileName().toString().endsWith(".png"))
     .sorted(Comparator.comparing(Path::toString).reversed()).limit(64).toList()){
    BufferedImage im=ImageIO.read(file.toFile());if(im!=null)images.add(im);
   }
  }
  if(!Files.isDirectory(folder)&&Files.isRegularFile(sample(kind))){
   BufferedImage im=ImageIO.read(sample(kind).toFile());if(im!=null)images.add(im);
  }
  return images;
 }
 synchronized void resetTraining()throws Exception{
  Path backup=dir().resolve("training-backup-"+System.currentTimeMillis());Files.createDirectories(backup);
  for(Path path:new Path[]{dir().resolve("pocket-training"),sample("empty"),sample("full"),
      dir().resolve("pocket-model.bin"),dir().resolve("pocket-model.dirty"),dir().resolve("pocket-model.samples.sha256")})
   if(Files.exists(path))Files.move(path,backup.resolve(path.getFileName()));
  visionModel=null;
  log("Навчання перенесено до "+backup.getFileName());
 }
 private transient volatile PocketML.Model visionModel;
 String trainingSignature()throws Exception{
  var digest=java.security.MessageDigest.getInstance("SHA-256");
  for(String kind:java.util.List.of("empty","full")){
   Path folder=dir().resolve("pocket-training").resolve(kind);
   java.util.List<Path> files=new ArrayList<>();
   if(Files.isDirectory(folder))try(var paths=Files.list(folder)){
    files=paths.filter(v->v.getFileName().toString().endsWith(".png"))
     .sorted(Comparator.comparing(Path::toString).reversed()).limit(64).toList();
   }
   if(!Files.isDirectory(folder)&&Files.isRegularFile(sample(kind)))files=java.util.List.of(sample(kind));
   digest.update(kind.getBytes(StandardCharsets.UTF_8));
   for(Path file:files){
    digest.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
    digest.update(Files.readAllBytes(file));
   }
  }
  return java.util.HexFormat.of().formatHex(digest.digest());
 }
 synchronized boolean modelCurrent()throws Exception{
  if(!Files.isRegularFile(dir().resolve("pocket-model.bin"))||Files.exists(dir().resolve("pocket-model.dirty")))return false;
  Path signature=dir().resolve("pocket-model.samples.sha256");
  String current=trainingSignature();
  // Establish a baseline for models created before external editing was supported.
  if(!Files.exists(signature)){Files.writeString(signature,current);return true;}
  return current.equals(Files.readString(signature).trim());
 }
 Path trainingFolder()throws Exception{
  Path folder=dir().resolve("pocket-training");
  for(String kind:java.util.List.of("empty","full")){
   Path group=folder.resolve(kind);boolean existed=Files.isDirectory(group);
   Files.createDirectories(group);
   if(!existed&&Files.isRegularFile(sample(kind)))
    Files.copy(sample(kind),group.resolve("legacy.png"));
  }
  return folder;
 }
 synchronized PocketML.Model trainVision(Properties p)throws Exception{
  String signature=trainingSignature();
  var empty=trainingSamples("empty");var full=trainingSamples("full");
  require(!empty.isEmpty()&&!full.isEmpty(),"Додайте приклади обох класів у Vision.");
  int w=roiPixels(p,"roiX"),h=roiPixels(p,"roiY");
  for(var group:java.util.List.of(empty,full))for(int i=0;i<group.size();i++){
   var image=group.get(i);
   double ratio=(image.getWidth()/(double)image.getHeight())/(w/(double)h);
   require(abs(ratio-1)<.035,"Пропорції прикладу відрізняються від поточної області. Перевірте ROI або зберіть приклади знову.");
   group.set(i,resizeRoi(image,w,h));
  }
  var model=PocketML.train(empty,full,w,h);
  require(signature.equals(trainingSignature()),"Приклади змінилися під час навчання. Повторіть навчання.");
  Files.createDirectories(dir());
  PocketML.write(dir().resolve("pocket-model.bin"),model);
  Files.writeString(dir().resolve("pocket-model.samples.sha256"),signature);
  Files.deleteIfExists(dir().resolve("pocket-model.dirty"));
  visionModel=model;
  log("Модель навчено • перевірка "+model.correct()+"/"+model.tested());
  return model;
 }
 synchronized PocketML.Model visionModel(BufferedImage frame)throws Exception{
  if(!modelCurrent())return null;
  var model=visionModel;
  Path file=dir().resolve("pocket-model.bin");
  if(model==null&&Files.isRegularFile(file)){model=PocketML.read(file);visionModel=model;}
  return model!=null&&model.width()==frame.getWidth()&&model.height()==frame.getHeight()?model:null;
 }
 static void view(Camera cam,Location pos)throws Exception{
  require(pos!=null&&pos.isInitialized(),"Не задано координати");
  cam.getHead().moveToSafeZ();
  Location xy=pos.convertToUnits(cam.getLocation().getUnits());
  cam.moveTo(cam.getLocation().derive(xy.getX(),xy.getY(),null,null));
 }
 String ocr(boolean move)throws Exception{
  Camera c=getCamera();
  if(move){require(getOcrRegion()!=null&&getOcrRegion().getOffsets()!=null,"Налаштуйте OCR Region");view(c,getOcrLocation());}
  snapshot(c.lightSettleAndCapture(),"label");
  Path home=Path.of(System.getProperty("eco.home"));
  Process proc=new ProcessBuilder(home.resolve("runtime/python.exe").toString(),"-X","utf8",home.resolve("ocr.py").toString(),sample("label").toString(),root().getParent().resolve("parts.xml").toString()).redirectErrorStream(true).start();
  if(!proc.waitFor(30,TimeUnit.SECONDS)){proc.destroyForcibly();throw new Exception("OCR timeout");}
  String output=new String(proc.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
  require(proc.exitValue()==0,output);return output;
 }
 @Override public void prepareForJob(boolean visit)throws Exception{
  try{prepareChecked(visit);}
  catch(Exception ex){recordFailure("PREPARE_FAILED",ex);throw ex;}
 }
 void prepareChecked(boolean visit)throws Exception{
  Properties p=settings();
  retireVisionStop();
  require(on(p,"armed"),"Робочу подачу вимкнено в налаштуваннях EcoFeed");
  Path stop=dir().resolve("STOP");
  if(Files.exists(stop))require(false,"STOP: "+Files.readString(stop));
  if(!visit&&on(p,"ocr")){
   String result=ocr(true);
   require(!result.contains("Перевірте символи")&&getPart()!=null&&result.lines().anyMatch(l->l.equals("Part ID    "+getPart().getId())),result);
  }
  if(visit)assertCalibrated(false);
 }
 record Holes(Location first,Location second){}
 private transient Holes measuredHoles;
 record FeedFeedback(double correction,Location anchor,double ux,double uy,double pitch){}
 private transient FeedFeedback feedFeedback;
 static Location midpoint(Holes h){
  return h.first().add(h.second()).multiply(.5,.5,0,0);
 }
 // The perforations repeat each pitch. Only a small, unambiguous phase error
 // is suitable for correction of the next commanded stroke.
 static double feedbackCorrection(Location before,Location after,double ux,double uy,double pitch,double applied,double limit,double lateralLimit){
  if(!Double.isFinite(limit)||limit<=0||limit>=pitch/2||!Double.isFinite(lateralLimit)||lateralLimit<=0)return 0;
  double dx=after.getX()-before.getX(),dy=after.getY()-before.getY();
  double along=dx*ux+dy*uy,across=abs(dx*uy-dy*ux);
  double phase=along-rint(along/pitch)*pitch;
  if(!Double.isFinite(phase)||!Double.isFinite(across)||across>lateralLimit||abs(phase)>=pitch/2-.1)return 0;
  double change=abs(phase)<.05?0:-phase;
  return max(-limit,min(limit,applied+change));
 }
 static Location[] extendRoute(Location[] route,double correction)throws Exception{
  if(correction==0)return route;
  double dx=route[2].getX()-route[1].getX(),dy=route[2].getY()-route[1].getY(),length=hypot(dx,dy);
  require(length>0&&abs(correction)<length/2,"Перевірте поправку протяжки");
  Location shift=xyz(correction*dx/length,correction*dy/length,0);
  Location[] adjusted=route.clone();
  adjusted[2]=route[2].add(shift);adjusted[3]=route[3].add(shift);
  return adjusted;
 }
 double takeFeedback(Properties p)throws Exception{
  FeedFeedback f=feedFeedback;feedFeedback=null;
  if(f==null||measuredHoles==null)return 0;
  if(abs(f.correction())>num(p,"strokeLimit"))return 0;
  Location[] q=path(p);double dx=q[2].getX()-q[1].getX(),dy=q[2].getY()-q[1].getY(),d=hypot(dx,dy);
  if(d<=0||abs(d-f.pitch())>.001||hypot(dx/d-f.ux(),dy/d-f.uy())>.01
   ||xyDistance(midpoint(measuredHoles),f.anchor())>.15)return 0;
  if(f.correction()!=0)log(String.format(Locale.US,"Наступна протяжка • поправка %+.3f мм",f.correction()));
  return f.correction();
 }
 void rememberFeedback(Holes before,Properties p,double applied)throws Exception{
  feedFeedback=null;
  if(before==null||measuredHoles==null)return;
  Location[] q=path(p);double dx=q[2].getX()-q[1].getX(),dy=q[2].getY()-q[1].getY(),d=hypot(dx,dy);
  if(d<=0)return;
  Location after=midpoint(measuredHoles);
  double correction=feedbackCorrection(midpoint(before),after,dx/d,dy/d,num(p,"distance"),applied,num(p,"strokeLimit"),num(p,"maxShift"));
  if(correction!=0){
   feedFeedback=new FeedFeedback(correction,after,dx/d,dy/d,d);
   log(String.format(Locale.US,"Після протяжки • поправка наступного кроку %+.3f мм",correction));
  }
 }
 static double xyDistance(Location a,Location b){
  return hypot(a.getX()-b.getX(),a.getY()-b.getY());
 }
 record StrokeMeasurement(double commanded,double measured,double error,double oldTrim,double suggested,double lateral){}
 static StrokeMeasurement strokeMeasurement(Holes before,Holes after,double ux,double uy,double pitch,double trim,double lateralLimit)throws Exception{
  require(pitch>0&&Double.isFinite(pitch)&&abs(hypot(ux,uy)-1)<.001,"Некоректний напрямок протяжки");
  Location a=midpoint(before),b=midpoint(after);
  double dx=b.getX()-a.getX(),dy=b.getY()-a.getY();
  double along=dx*ux+dy*uy,lateral=abs(dx*uy-dy*ux);
  double phase=along-rint(along/pitch)*pitch;
  double ax=before.second().getX()-before.first().getX(),ay=before.second().getY()-before.first().getY();
  double bx=after.second().getX()-after.first().getX(),by=after.second().getY()-after.first().getY();
  require(Double.isFinite(phase)&&lateral<=lateralLimit&&hypot(ax-bx,ay-by)<.2&&abs(phase)<pitch/2-.2,
   "Неоднозначне вимірювання протяжки. Перевірте отвори та поперечне зміщення; поправку не змінено.");
  double suggested=trim-phase;
  require(abs(suggested)<pitch/2,"Рекомендована поправка завелика. Перевірте механіку.");
  return new StrokeMeasurement(pitch+trim,pitch+phase,phase,trim,suggested,lateral);
 }
 /** One real stroke, measured with holes before and after. No pick is performed. */
 synchronized StrokeMeasurement calibratedStroke(Nozzle nozzle,Properties p)throws Exception{
  var machine=Configuration.get().getMachine();
  require(p.equals(settings())&&isEnabled()&&machine.isEnabled()&&machine.isHomed(),
   "Звірте збережені параметри, фідер, станок і Home");
  guard(p,true,true);
  require(nozzle!=null&&nozzle.getPart()==null,"Для каліброваної подачі потрібне вільне сопло.");
  double pitch=num(p,"distance"),trim=num(p,"strokeTrim");
  require(abs(pitch-4)<.001,"Для калібрування потрібен номінальний крок перфорації 4 мм.");
  resetCalibration();feedFeedback=null;
  try{
   assertCalibrated(false);
   Holes before=measuredHoles;
   Location[] q=path(p);
   double dx=q[2].getX()-q[1].getX(),dy=q[2].getY()-q[1].getY(),d=hypot(dx,dy);
   require(before!=null&&d>0,"Не визначено початкові отвори");
   if(on(p,"useN1"))advanceN1(nozzle,p,true,0);else advance(nozzle,0);
   // Wider search is for measurement only. It never changes the production pick offset.
   Holes after;
   try{after=measureHoles(1.9);}
   catch(Exception ex){throw new Exception("Протяжку виконано, але отвори після руху не підтверджено. Поправку не змінено. "+ex.getMessage(),ex);}
   var result=strokeMeasurement(before,after,dx/d,dy/d,pitch,trim,num(p,"maxShift"));
   log(String.format(Locale.US,"Калібрована подача • команда %.3f мм • оцінка %.3f мм • похибка %+.3f мм • нова поправка %+.3f мм",
    result.commanded(),result.measured(),result.error(),result.suggested()));
   return result;
  }finally{resetCalibration();feedFeedback=null;newTapeDrained=false;selectedPocketShift=null;}
 }
 static Holes matchHoles(java.util.List<Location> candidates,Location a,Location b,double limit)throws Exception{
  a=mm(a);b=mm(b);
  require(a.isInitialized()&&b.isInitialized()&&abs(xyDistance(a,b)-4)<.55&&limit>0,
   "Перевірте координати двох сусідніх отворів і ліміт зміщення");
  double length=xyDistance(a,b),ux=(b.getX()-a.getX())/length,uy=(b.getY()-a.getY())/length;
  double mx=(a.getX()+b.getX())/2,my=(a.getY()+b.getY())/2;
  // Hough can report the same physical hole more than once.
  var unique=new ArrayList<Location>();
  for(Location raw:candidates){
   Location p=mm(raw);
   if(p.isInitialized()&&unique.stream().noneMatch(q->xyDistance(p,q)<.3))unique.add(p);
  }
  // The saved points establish direction and midpoint. The tape pitch is 4 mm,
  // even when the two manually recorded points have slightly different spacing.
  require(limit<2,"Ліміт зміщення отворів має бути менше 2 мм через повторення перфорації.");
  double bound=limit,best=Double.POSITIVE_INFINITY,second=Double.POSITIVE_INFINITY;
  Holes result=null;
  for(Location x:unique)for(Location y:unique){
   if(x==y)continue;
   double dx=y.getX()-x.getX(),dy=y.getY()-x.getY();
   double pitch=hypot(dx,dy),along=dx*ux+dy*uy,across=abs(dx*uy-dy*ux);
   double shift=hypot((x.getX()+y.getX())/2-mx,(x.getY()+y.getY())/2-my);
   if(abs(pitch-4)>.35||along<=0||across>.5||shift>bound)continue;
   double score=shift+.5*across+.5*abs(pitch-4);
   if(score<best){second=best;best=score;result=new Holes(x,y);}
   else if(score<second)second=score;
  }
  require(result!=null,String.format(Locale.US,
   "Не знайдено пари біля опорної точки (кандидатів %d, записаний крок %.3f мм, ліміт %.3f мм).",
   unique.size(),length,bound));
  require(second-best>.15,"Знайдено кілька однаково близьких пар отворів. Перевірте кадр прив’язки.");
  return result;
 }
 Holes measureHoles(double limit)throws Exception{
  Camera cam=getCamera();
  Location a=mm(getHole1Location()),b=mm(getHole2Location()),pick=mm(super.getPickLocation(1,null));
  require(a.isInitialized()&&b.isInitialized()&&pick.isInitialized(),"Задайте координати отворів і Z деталі");
  Location center=xyz((a.getX()+b.getX())/2,(a.getY()+b.getY())/2,pick.getZ())
   .derive(null,null,null,cam.getLocation().getRotation());
  MovableUtils.moveToLocationAtSafeZ(cam,center);
  BufferedImage frame=cam.lightSettleAndCapture();Location scale=mm(cam.getUnitsPerPixelAtZ());
  var candidates=new ArrayList<Location>();
  try{
   for(var d:Optics.findAll(frame,abs(scale.getX()),abs(scale.getY())))
    candidates.add(mm(VisionUtils.getPixelLocation(cam,d.x(),d.y())));
   return matchHoles(candidates,a,b,limit);
  }catch(Exception ex){
   snapshot(frame,"holes-failed");
   log("Holes failed • "+ex.getMessage()+" • camera "+fmt(cam.getLocation())+" • candidates "+
    candidates.stream().map(EcoFeed::fmt).toList());
   throw ex;
  }
 }
 @Override public void assertCalibrated(boolean feed)throws Exception{
  setCalibrationTrigger(CalibrationTrigger.OnEachTapeFeed);
  if(visionOffset!=null&&!feed&&measuredHoles!=null)return;
  resetCalibration();measuredHoles=null;
  try{
   Properties p=settings();Camera cam=getCamera();
   Location a=mm(getHole1Location()),b=mm(getHole2Location()),pick=mm(super.getPickLocation(1,null));
   Holes holes=measureHoles(num(p,"maxShift"));
   double angle=toDegrees(atan2(holes.second().getY()-holes.first().getY(),holes.second().getX()-holes.first().getX()));
   double original=toDegrees(atan2(b.getY()-a.getY(),b.getX()-a.getX()));
   double delta=atan2(sin(toRadians(angle-original)),cos(toRadians(angle-original)));
   Location nominalMid=a.add(b).multiply(.5,.5,0,0);
   Location measuredMid=holes.first().add(holes.second()).multiply(.5,.5,0,0);
   Location corrected=measuredMid.add(pick.subtract(nominalMid).rotateXy(toDegrees(delta)))
    .derive(null,null,pick.getZ(),pick.getRotation()+toDegrees(delta));
   Location offset=pick.subtractWithRotation(corrected).derive(null,null,0.0,null);
   require(hypot(offset.getX(),offset.getY())<=num(p,"maxShift"),String.format(Locale.US,
    "Зміщення позиції %.3f мм перевищує ліміт Vision %.3f мм. Перевірте прив’язку; стан стрічки невідомий.",
    hypot(offset.getX(),offset.getY()),num(p,"maxShift")));
   measuredHoles=holes;setVisionOffset(offset);
   log("holes calibrated "+fmt(offset));
  }catch(Exception ex){resetCalibration();measuredHoles=null;throw new Exception("EcoFeed • Прив’язка отворів: "+ex.getMessage(),ex);}
 }
 void log(String msg)throws Exception{
  Files.createDirectories(dir());
  Files.writeString(dir().resolve("events.log"),java.time.LocalDateTime.now()+" "+msg+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
 }
 void recordFailure(String event,Exception ex){
  try{log(event+" "+ex);}catch(Exception failure){ex.addSuppressed(failure);System.err.println("EcoFeed: "+failure);}
 }
 void lock(Exception ex){
  try{Files.createDirectories(dir());Files.writeString(dir().resolve("STOP"),ex.toString());log("STOP "+ex);}
  catch(Exception failure){System.err.println("EcoFeed: не вдалося записати STOP або журнал: "+failure);ex.addSuppressed(failure);}
 }
 void guard(Properties p)throws Exception{
  guard(p,false);
 }
 void guard(Properties p,boolean manualTest)throws Exception{
  guard(p,manualTest,false);
 }
 void guard(Properties p,boolean manualTest,boolean holesOnly)throws Exception{
  setCalibrationTrigger(CalibrationTrigger.OnEachTapeFeed);
  retireVisionStop();
  var checks=blockingChecks(p);
  for(var check:checks){
   if(holesOnly&&(check.name().equals("Фон порожньої кишені")||check.name().equals("Деталь")))continue;
   if(manualTest&&check.name().equals("Дозвіл подачі"))continue;
   if(manualTest&&check.name().equals("Деталь")){
    require(getPart()!=null,"Виберіть деталь для ручного тесту");
    continue;
   }
   check.test().run();
  }
 }
 // Older versions saved ordinary pocket misses as STOP. Only retire those
 // known vision results. Motion failures and other STOP reasons stay intact.
 void retireVisionStop()throws Exception{
  Path stop=dir().resolve("STOP");
  if(!Files.isRegularFile(stop))return;
  String reason=Files.readString(stop);
  if(recoverableVisionStop(reason)){
   log("Попередній STOP розпізнавання знято • "+reason);
   Files.delete(stop);
  }
 }
 static boolean recoverableVisionStop(String reason){
  return reason.startsWith("java.lang.Exception: Перевірка кишені перед забором • EcoFeed • Невизначена кишеня")
   ||reason.startsWith("java.lang.Exception: Перевірка кишені після протяжки • Порожньо після протяжки")
   ||reason.startsWith("java.lang.Exception: Перевірка кишені після протяжки • EcoFeed • Невизначена кишеня")
   ||reason.startsWith("java.lang.Exception: EcoFeed • Після забору кишеня не порожня");
 }
 @FunctionalInterface interface Check {void run()throws Exception;}
 record BlockCheck(String name,Check test){}
 java.util.List<BlockCheck> blockingChecks(Properties p){
  var checks=new ArrayList<BlockCheck>();
  checks.add(new BlockCheck("Дозвіл подачі",()->require(on(p,"armed"),"Робочу подачу вимкнено в налаштуваннях EcoFeed")));
  checks.add(new BlockCheck("STOP",()->{
   Path stop=dir().resolve("STOP");
   if(Files.exists(stop))require(false,"STOP: "+Files.readString(stop));
  }));
  // An EcoFeed may be both a cloning source and an operational feeder.
  checks.add(new BlockCheck("Деталь",()->require(getPart()!=null,"Виберіть деталь для фідера")));
  checks.add(new BlockCheck("Home",()->require(Configuration.get().getMachine().isHomed(),"Потрібен Home")));
  checks.add(new BlockCheck("Інструмент і траєкторія",()->{
   if(on(p,"useN1"))validateN1(p);
   else {
    require(getActuator()!=null,"Виберіть актуатор у Push-Pull Motion");
    validateWorkingPath(p);
   }
  }));
  checks.add(new BlockCheck("Ліміти Vision",()->visionLimits(p)));
  {
   checks.add(new BlockCheck("Крок і режим",()->{
   validateCycleSettings();
   }));
   checks.add(new BlockCheck("Фон порожньої кишені",()->{
   require(Files.isRegularFile(sample("empty")),"Навчіть порожню кишеню");
   BufferedImage empty=ImageIO.read(sample("empty").toFile());
   require(empty!=null&&empty.getWidth()>=8&&empty.getHeight()>=8,"Некоректний еталон порожньої кишені");
   }));
  }
  return checks;
 }
 String blockingReport()throws Exception{
  var out=new StringBuilder("Перевірка EcoFeed • "+getName()+"\n");
  for(var check:blockingChecks(settings())){
   try{check.test().run();out.append("✓ ").append(check.name()).append("\n");}
   catch(Exception ex){out.append("✗ ").append(check.name()).append(" • ").append(ex.getMessage()==null?ex.toString():ex.getMessage()).append("\n");}
  }
  out.append("Фідер у таблиці: ").append(isEnabled()?"увімкнений":"вимкнений");
  out.append("\nСтанок: ").append(Configuration.get().getMachine().isEnabled()?"увімкнений":"вимкнений");
  Path journal=dir().resolve("events.log");
  if(Files.isRegularFile(journal)){
   try(var channel=Files.newByteChannel(journal)){
    long size=channel.size();channel.position(Math.max(0,size-65536));
    var buf=java.nio.ByteBuffer.allocate((int)Math.min(size,65536));
    while(buf.hasRemaining()&&channel.read(buf)>0){}
    String[] lines=new String(buf.array(),0,buf.position(),StandardCharsets.UTF_8).split("\\R");
    for(int i=lines.length-1;i>=0;i--)if(lines[i].contains(" FEED_FAILED ")||lines[i].contains(" PREPARE_FAILED ")||lines[i].contains(" TEST_WARNING ")||lines[i].contains(" STOP ")){
     out.append("\nОстання помилка в журналі: ").append(lines[i]);break;
    }
   }catch(IOException ex){out.append("\nЖурнал недоступний: ").append(ex.getMessage());}
  }
  out.append("\nПеревірка без руху. Камера й механіка під час подачі можуть виявити додаткову помилку.");
  return out.toString();
 }
 transient String pocketReason="";
 int inspect(Properties p)throws Exception{return inspect(p,false);}
 int inspect(Properties p,boolean preview)throws Exception{
  return inspectFrame(p,pocket(p,true),preview);
 }
 int inspectFrame(Properties p,BufferedImage frame,boolean preview)throws Exception{
  var model=visionModel(frame);
  require(model!=null,"У Vision зберіть приклади та натисніть «Навчити модель» для поточного розміру області.");
  var result=PocketML.predict(frame,model,count(p,"confidence",1,100));
  int state=result.state();
  pocketReason=String.format(Locale.US,"%s • оцінка деталі %.1f%% • перевірка %d/%d",
   result.reason(),100*result.probability(),model.correct(),model.tested());
  snapshot(frame,"last-check");
  if(state<0)snapshot(frame,"uncertain");
  log(status(state)+" • "+pocketReason);
  if(preview)return state;
  require(state>=0,"Кишеню не розпізнано. "+pocketReason+". Перегляньте uncertain.png у Контроль → Журнал і фото.");return state;
 }
 Nozzle n1()throws Exception{
  Nozzle n=Configuration.get().getMachine().getDefaultHead().getDefaultNozzle();
  require("N1".equals(n.getName()),"Основне сопло має бути N1");
  return n;
 }
 void checkPeelDrive()throws Exception{
  Actuator peel=getActuator2();
  if(peel!=null&&peel!=getActuator())
   throw new Exception("EcoFeed • N1 не керує окремим приводом зняття плівки «"+peel.getName()+"». Виберіть інструмент у EcoFeed → Push-Pull Motion і збережіть. Для окремого зняття плівки використовуйте штатний Push-Pull.");
 }
 void validateN1(Properties p)throws Exception{
  require(n1().getNozzleTip()!=null&&n1().getPart()==null,"N1 має бути з наконечником без деталі");
  require(getCalibrationTrigger()==CalibrationTrigger.OnEachTapeFeed,"Натисніть «Зберегти» для N1 з калібруванням OnEachTapeFeed");
  validateCycleSettings();
  checkPeelDrive();
  require(abs(getPartPitch().convertToUnits(Millimeters).getValue()-num(p,"distance"))<.001&&abs(getFeedPitch().convertToUnits(Millimeters).getValue()-num(p,"distance"))<.001,"Перевірте крок N1");
  validateWorkingPath(p);
 }
 void validateCycleSettings()throws Exception{
  FeedOptions mode=getFeedOptions();
  require(mode==FeedOptions.Normal||mode==FeedOptions.SkipNext,
   "Режим подачі: "+mode+". Установіть Normal у налаштуваннях фідера.");
  double part=getPartPitch().convertToUnits(Millimeters).getValue();
  double feed=getFeedPitch().convertToUnits(Millimeters).getValue();
  require(getPartsPerFeedCycle()==1&&getFeedMultiplier()==1&&abs(feed-part)<.001,String.format(Locale.US,
   "За цикл: %d кишень, множник %d, крок деталі %.3f мм, крок подачі %.3f мм. Для EcoFeed задайте однакові кроки та множник 1 у Push-Pull Motion і збережіть.",
   getPartsPerFeedCycle(),getFeedMultiplier(),part,feed));
 }
 void validateWorkingPath(Properties p)throws Exception{
  Location[] written={getFeedMid1Location(),getFeedMid2Location()},planned=path(p);
  for(int i=0;i<2;i++)require(mm(written[i]).getLinearDistanceTo(planned[i+1])<.002&&abs(mm(written[i]).getZ()-planned[i+1].getZ())<.002,"Z або точки подачі змінилися. Натисніть «Зберегти».");
 }
 static Location residual(BufferedImage im,double sx,double sy,double limit)throws Exception{
  var found=Optics.circles(im,sx,sy,1.5,false).stream().filter(d->hypot((d.x()-im.getWidth()*.5)*sx,(d.y()-im.getHeight()*.5)*sy)<.8).toList();
  require(found.size()==1,"Не знайдено одного отвору біля центра. N1 не опущено.");
  var dot=found.get(0);
  double dx=(dot.x()-im.getWidth()*.5)*sx,dy=(im.getHeight()*.5-dot.y())*sy;
  double margin=min(1.5,dot.diameter())/2-.05;
  require(hypot(dx,dy)<=limit&&hypot(dx,dy)<margin,String.format(Locale.US,"Отвір зміщений на %.3f мм. Допуск %.3f мм. N1 не опущено.",hypot(dx,dy),min(limit,margin)));
  return xyz(dx,dy,0);
 }
 Location locateN1Hole(Camera cam,Properties p)throws Exception{
  assertCalibrated(false);
  require(measuredHoles!=null,"Не визначено пару отворів. N1 не опущено.");
  return count(p,"hole",1,2)==1?measuredHoles.first():measuredHoles.second();
 }
 static Location[] alignN1(Location[] route,Location hole,Location fine,double rotation){
  Location[] result=new Location[route.length];
  double dx=hole.getX()+fine.getX()-route[0].getX(),dy=hole.getY()+fine.getY()-route[0].getY();
  for(int i=0;i<route.length;i++)result[i]=route[i].add(xyz(dx,dy,0)).derive(null,null,null,rotation);
  return result;
 }
 void advanceN1(Nozzle n,Properties p,boolean manual,double correction)throws Exception{
  validateN1(p);
  require(n==n1()&&(manual||n.getNozzleTip().getId().equals(load(dir().resolve("settings.ini")).getProperty("n1Tip"))),"Зміна наконечника N1. Перевірте параметри й підтвердьте дозвіл заново.");
  Location[] route=extendRoute(path(p),correction);
  forgetPickBeforeTapeMotion();
  Camera cam=getCamera();
  Location hole=locateN1Hole(cam,p);
  log("N1 camera check "+fmt(hole));
  Location plane=hole.derive(null,null,getPickLocation(1,null).getZ(),cam.getLocation().getRotation());
  MovableUtils.moveToLocationAtSafeZ(cam,plane);
  Location scale=mm(cam.getUnitsPerPixelAtZ());BufferedImage frame=cam.lightSettleAndCapture();
  snapshot(frame,"before-N1");
  Location center=mm(cam.getLocation()),nearest=null;double best=Double.POSITIVE_INFINITY,second=Double.POSITIVE_INFINITY;
  for(var d:Optics.findAll(frame,abs(scale.getX()),abs(scale.getY()))){
   Location point=mm(VisionUtils.getPixelLocation(cam,d.x(),d.y()));
   double dist=xyDistance(point,center);
   if(dist<best){second=best;best=dist;nearest=point;}else if(dist<second)second=dist;
  }
  double margin=.75-.05;
  require(nearest!=null&&second-best>.2&&best<margin&&best<=num(p,"maxShift"),
   "Отвір біля N1 не підтверджено. N1 не опущено.");
  Location fine=xyz(nearest.getX()-center.getX(),nearest.getY()-center.getY(),0);
  double speed=Configuration.get().getMachine().getSpeed()*count(p,"speed",1,100)/100.;
  require(speed>0&&speed<=1,"Швидкість N1");
  n.getHead().moveToSafeZ();
  Location here=mm(n.getLocation());
  route=alignN1(route,hole,fine,here.getRotation());
  log("N1 tool target "+fmt(route[1])+" end "+fmt(route[2]));
  require(here.getZ()>=route[0].getZ(),"Перевірте Z піднятого N1");
  double general=Configuration.get().getMachine().getSpeed();
  n.moveTo(route[0].derive(null,null,here.getZ(),null),general);
  for(int i=0;i<route.length;i++)n.moveTo(route[i],i==2?speed:general);
  n.moveToSafeZ();setFeedCount(getFeedCount()+1);resetCalibration();
 }
 void advance(Nozzle nozzle)throws Exception{
  advance(nozzle,0);
 }
 void advance(Nozzle nozzle,double correction)throws Exception{
  Location[] q=extendRoute(path(settings()),correction);
  forgetPickBeforeTapeMotion();
  double pullSpeed=count(settings(),"speed",1,100)/100.;
  setFeedSpeedPush1(1);setFeedSpeedPush2(pullSpeed);setFeedSpeedPushEnd(1);
  Location mid2=getFeedMid2Location(),mid3=getFeedMid3Location(),end=getFeedEndLocation();
  setFeedStartLocation(q[0]);setFeedMid2Location(q[2]);setFeedMid3Location(q[3]);setFeedEndLocation(q[3]);
  try{super.feed(nozzle);}
  finally{
   if(correction!=0){setFeedMid2Location(mid2);setFeedMid3Location(mid3);setFeedEndLocation(end);}
  }
 }
 /** Manual teaching stroke. Uses recorded geometry only and never calls Vision or production feed. */
 void manualStroke(Properties p,Object selected)throws Exception{
  var machine=Configuration.get().getMachine();
  require(machine.isEnabled()&&machine.isHomed(),"Увімкніть станок і виконайте Home");
  HeadMountable tool;
  if(Dashboard.N1_TOOL.equals(selected)){
   Nozzle n=n1();require(n.getPart()==null&&n.getNozzleTip()!=null,"Потрібне порожнє N1 з наконечником");tool=n;
  }else{
   require(selected instanceof Actuator,"Виберіть актуатор або N1 у Push-Pull Motion");
   tool=(Actuator)selected;
  }
  require(tool.getHead()!=null&&tool.getEffectiveSafeZ()!=null,"Налаштуйте головний інструмент і Safe Z");
  double safe=tool.getEffectiveSafeZ().convertToUnits(Millimeters).getValue();
  Location[] route=path(p,safe,true);
  forgetPickBeforeTapeMotion();
  double speed=machine.getSpeed()*count(p,"speed",1,100)/100.;
  require(speed>0&&speed<=1,"Перевірте швидкість");
  Actuator drive=tool instanceof Actuator a?a:null;
  boolean activated=false;
  tool.getHead().moveToSafeZ();
  Location here=mm(tool.getLocation());
  require(here.getZ()>=safe-.001,"Перевірте Safe Z інструмента");
  for(int i=0;i<route.length;i++)route[i]=route[i].derive(null,null,null,here.getRotation());
  try{
   double general=machine.getSpeed();
   tool.moveTo(here.derive(route[0].getX(),route[0].getY(),null,null),general);
   if(drive!=null){activated=true;drive.actuate(true);}
   for(int i=1;i<route.length;i++)tool.moveTo(route[i],i==2?speed:general);
   setFeedCount(getFeedCount()+1);
  }finally{
   resetCalibration();feedFeedback=null;newTapeDrained=false;selectedPocketShift=null;
   try{if(activated)drive.actuate(false);}
   finally{if(machine.isEnabled())tool.moveToSafeZ();}
  }
 }
 /** Manual pick at the recorded nominal position, without feeding or image checks. */
 void manualPick()throws Exception{
  var machine=Configuration.get().getMachine();
  require(machine.isEnabled()&&machine.isHomed(),"Увімкніть станок і виконайте Home");
  require(getPart()!=null,"Виберіть деталь фідера");
  Object selected=ToolGuard.selection().nozzle();
  require(selected instanceof Nozzle,"Виберіть сопло");
  Nozzle n=(Nozzle)selected;
  require(n.getPart()==null&&n.getNozzleTip()!=null&&n.getCompatibleNozzleTips(getPart()).contains(n.getNozzleTip()),
   "Потрібне порожнє сопло із сумісним наконечником");
  Location pick=getPickLocation(1,Location.origin);
  require(pick!=null&&pick.isInitialized(),"Задайте координати та Z деталі");
  MovableUtils.moveToLocationAtSafeZ(n,pick);
  try{n.pick(getPart(),this);}finally{n.moveToSafeZ();}
 }
 private final transient ThreadLocal<Properties> pickOnly=new ThreadLocal<>();
 private transient volatile boolean newTapeDrained;
 private transient volatile Location selectedPocketShift;
 private transient volatile Location pendingPick;
 private transient volatile Location unconfirmedPick;
 boolean hasPendingPick(){return pendingPick!=null||unconfirmedPick!=null;}
 void forgetPickBeforeTapeMotion(){pendingPick=null;unconfirmedPick=null;}
 BufferedImage trainingPocket(Properties p)throws Exception{
  assertCalibrated(false);return pocketAt(p,super.getPickLocation(1,null));
 }
 void beginPick(Properties p)throws Exception{
  if(on(p,"post")||on(p,"newFeeder")){
   pendingPick=getPickLocation();unconfirmedPick=null;
  }
 }
 void recheckLastPick(Properties p)throws Exception{
  if(pendingPick==null)pendingPick=unconfirmedPick;
  verifyPendingPick(p);
 }
 void verifyPendingPick(Properties p)throws Exception{
  Location target=pendingPick;
  if(target==null)return;
  try{
   int state=inspectFrame(p,pocketAt(p,target),false);
   require(state==0,"Попередній забір не підтверджено: у тій самій кишені досі є деталь. Повторний забір і протяжку скасовано. Перевірте вакуум, Z та зображення.");
   unconfirmedPick=null;
   log("Порожню кишеню після забору підтверджено");
  }catch(Exception ex){unconfirmedPick=target;throw ex;}
  finally{pendingPick=null;}
 }
 /** Positions already exposed downstream of the normal pick point. */
 static Location pocketShift(Location start,Location end,int index,double pitch)throws Exception{
  double dx=end.getX()-start.getX(),dy=end.getY()-start.getY(),length=hypot(dx,dy);
  require(index>=0&&pitch>0&&length>0,"Перевірте напрямок і крок кишень");
  return xyz(index*pitch*dx/length,index*pitch*dy/length,0);
 }
 boolean selectExposedPocket(Properties p)throws Exception{
  selectedPocketShift=null;
  resetCalibration();assertCalibrated(false);
  Location base=super.getPickLocation();
  Location[] route=path(p);
  int n=count(p,"newPockets",1,16);
  Location first=null;boolean uncertain=false;
  for(int i=0;i<n;i++){
   Location shift=pocketShift(route[1],route[2],i,num(p,"distance"));
   BufferedImage frame=pocketAt(p,base.add(shift),"open-view-"+(i+1));
   snapshot(frame,"open-pocket-"+(i+1));
   int state=inspectFrame(p,frame,true);
   log("Відкрита кишеня "+(i+1)+" • "+status(state));
   if(state==1&&first==null)first=shift;
   if(state<0)uncertain=true;
  }
  if(first!=null){
   require(inspectFrame(p,pocketAt(p,base.add(first)),false)==1,
    "Вибрана відкрита кишеня змінилася. Повторіть перевірку.");
   selectedPocketShift=first;
   return true;
  }
  require(!uncertain,"Не всі відкриті кишені розпізнано. Протяжку скасовано.");
  newTapeDrained=true;
  log("Відкриті кишені вичерпано • перехід до звичайної подачі");
  return false;
 }
 void pickWithoutFeed(Properties saved)throws Exception{
  selectedPocketShift=null;
  require(isEnabled()&&saved.equals(settings()),"Звірте фідер і збережені параметри");
  var machine=Configuration.get().getMachine();
  require(machine.isEnabled()&&machine.isHomed(),"Спершу увімкніть станок і виконайте Home");
  guard(saved,true);
  require(getCalibrationTrigger()!=CalibrationTrigger.None,"Потрібна калібровка отворів для забору");
  require(Files.isRegularFile(sample("empty")),"Спершу навчіть порожню кишеню");
  var n=n1();
  require(n.getNozzleTip()!=null&&n.getCompatibleNozzleTips(getPart()).contains(n.getNozzleTip()),"Перевірте сумісність встановленого наконечника N1 з деталлю");
  require(machine.getDefaultHead().getNozzles().size()==1&&n.getPart()==null,"Потрібне одне вільне сопло N1");
  pickOnly.set(saved);
  try{org.openpnp.gui.FeedersPanel.pickFeeder(this);}finally{pickOnly.remove();}
 }
 @Override public synchronized void feed(Nozzle nozzle)throws Exception{
  try{feedChecked(nozzle);}
  catch(Exception ex){recordFailure("FEED_FAILED",ex);throw ex;}
 }
 void feedChecked(Nozzle nozzle)throws Exception{
  Properties current=settings();
  verifyPendingPick(current);
  Properties one=pickOnly.get();
  if(one!=null){
   require(nozzle==n1()&&nozzle.getPart()==null&&settings().equals(one),"Змінилося сопло або параметри");
   guard(one,true);resetCalibration();assertCalibrated(false);
   log("pick-only inspection "+fmt(getPickLocation()));
   require(inspect(one)==1,"Кишеня порожня. Забір скасовано без протяжки.");
   return;
  }
  cycle(nozzle,current,false);
 }
 static class TestWarning extends Exception {
  TestWarning(Exception cause){super(cause.getMessage(),cause);}
 }
 boolean cycle(Nozzle nozzle,Properties p,boolean test)throws Exception{
  guard(p,test);
  selectedPocketShift=null;
  if(on(p,"newFeeder")&&!newTapeDrained){
   if(selectExposedPocket(p))return false;
  }
  String stage="Перевірка інструмента";
  try{
   if(on(p,"useN1"))require(nozzle==n1(),"Для подачі потрібне сопло N1");
   stage="Калібрування отворів";
   resetCalibration();assertCalibrated(false);
   stage="Перевірка кишені перед забором";
   int state=inspect(p);
   if(getFeedOptions()==FeedOptions.SkipNext){
    setFeedOptions(FeedOptions.Normal);
    log("Пропуск наступної протяжки виконано • режим Normal");
    require(state==1,"Протяжку одноразово пропущено за командою SkipNext. Кишеня порожня. Наступний запит використає Normal.");
    return false;
   }
   if(state==1){log("present: no advance");return false;}
   require(state==0,"Невизначена кишеня. Протяжку скасовано.");
   stage="Протяжка";
   Holes before=measuredHoles;double correction=takeFeedback(p);
   log("advance 1");
   if(on(p,"useN1"))advanceN1(nozzle,p,test,correction);
   else if(correction==0)advance(nozzle);else advance(nozzle,correction);
   stage="Калібрування після протяжки";
   resetCalibration();assertCalibrated(false);
   rememberFeedback(before,p,correction);
   stage="Перевірка кишені після протяжки";
   require(inspect(p)==1,"Порожньо після протяжки. Повторіть подачу після перевірки стрічки.");
   return true;
  }catch(Exception ex){
   Exception detail=new Exception(stage+" • "+ex.getMessage(),ex);
   if(test){
    try{log("TEST_WARNING "+detail);}catch(Exception logging){ex.addSuppressed(logging);}
    throw new TestWarning(detail);
   }
   try{log("CYCLE_WARNING "+detail);}catch(Exception logging){ex.addSuppressed(logging);}
   throw detail;
  }
 }
 /** One explicit test feed and pick. The software production permission does not apply. */
 synchronized boolean testFeedAndPick(Nozzle nozzle,Properties confirmed)throws Exception{
  Properties p=settings();var machine=Configuration.get().getMachine();
  require(p.equals(confirmed)&&isEnabled()&&machine.isEnabled()&&machine.isHomed(),
   "Звірте збережені параметри, фідер, станок і Home");
  require(getPart()!=null&&nozzle!=null&&nozzle.getPart()==null&&nozzle.getNozzleTip()!=null
   &&nozzle.getCompatibleNozzleTips(getPart()).contains(nozzle.getNozzleTip()),
   "Виберіть порожнє сопло із сумісним наконечником");
  try{
   verifyPendingPick(p);
   cycle(nozzle,p,true);
   nozzle.moveToPickLocation(this);
   try{nozzle.pick(getPart(),this);}finally{if(machine.isEnabled())nozzle.moveToSafeZ();}
   beginPick(p);
   boolean vacuumChecked=nozzle.isPartOnEnabled(Nozzle.PartOnStep.AfterPick);
   if(vacuumChecked)
    require(nozzle.isPartOn(),"Датчик вакууму не підтвердив утримання деталі.");
   else log("Датчик утримання після забору вимкнено • фізичний вакуум не підтверджено");
   if(pendingPick!=null)verifyPendingPick(p);
   else require(inspect(p)==0,"Після тестового забору кишеня не порожня. Перевірте вакуум, Z і координати.");
   log("pick; test feed completed");
   return vacuumChecked;
  }finally{selectedPocketShift=null;}
 }
 @Override public synchronized void postPick(Nozzle nozzle)throws Exception{
  try{
   Properties p=settings();
   beginPick(p);
   super.postPick(nozzle);
   if(!nozzle.isPartOnEnabled(Nozzle.PartOnStep.AfterPick))
    log("Увага • перевірку вакууму після забору вимкнено в налаштуваннях наконечника");
   if(pendingPick!=null)verifyPendingPick(p);
   else if(on(p,"post")||on(p,"newFeeder")||selectedPocketShift!=null)
    require(inspect(p)==0,"Після забору кишеня не порожня. Перевірте вакуум, Z і координати.");
   log("pick; completed");
  }catch(Exception ex){
   if(pendingPick!=null){unconfirmedPick=pendingPick;pendingPick=null;}
   recordFailure("PICK_WARNING",ex);throw ex;
  }
  finally{selectedPocketShift=null;}
 }
 // EcoFeed uses its own tape/vision alignment. The inherited pick nudging
 // correction must stay disabled even when an older profile is loaded.
 @Override public PickOffsetCorrection getPickOffsetCorrection(){
  PickOffsetCorrection correction=super.getPickOffsetCorrection();
  if(correction!=null&&correction.isEnabled()){
   correction.setEnabled(false);correction.reset();
  }
  return correction;
 }
  @Override public Location getPickLocation()throws Exception{
  getPickOffsetCorrection();Location pick=super.getPickLocation(),shift=selectedPocketShift;
  return shift==null?pick:pick.add(shift);
 }
 @Override public Location getPickLocation(long index,Location visionOffset){
  getPickOffsetCorrection();return super.getPickLocation(index,visionOffset);
 }
 @Override public PropertySheet[] getPropertySheets(){
  getPickOffsetCorrection();
  PropertySheet[] base=Arrays.stream(super.getPropertySheets())
   .filter(sheet->!(sheet instanceof org.openpnp.gui.support.PickOffsetCorrectionPropertySheet))
   .filter(sheet->NativeText.wizardIs(sheet,"ReferencePushPullFeederConfigurationWizard"))
   .toArray(PropertySheet[]::new);
  PropertySheet rawConfig=Arrays.stream(base).findFirst().orElse(null);
  class Pages {
   Dashboard dashboard;JPanel config;
   Dashboard dashboard(){if(dashboard==null)dashboard=new Dashboard(EcoFeed.this);return dashboard;}
   JPanel configuration(PropertySheet sheet){
    if(config==null){
     config=sheet.getPropertySheetPanel();
     EcoLocations.install(config,EcoFeed.this,dashboard());VisionLabels.install(config,EcoFeed.this,dashboard());CloneFiles.install(config,EcoFeed.this,dashboard());
     EcoTape.install(config,dashboard());
     JPanel vision=VisionLabels.findVision(config);
     if(vision!=null)dashboard().attachVision(vision);
     config=dashboard().configurationPanel(config);
    }
    return config;
   }
  }
  Pages pages=new Pages();
  PropertySheet[] inherited=Arrays.stream(base)
   .map(sheet->new PropertySheet(){
    public String getPropertySheetTitle(){return sheet.getPropertySheetTitle();}
    public JPanel getPropertySheetPanel(){return pages.configuration(sheet);}
   })
   .toArray(PropertySheet[]::new);
  String[] titles={"Push-Pull Motion","Vision","Штифт","Тести","Контроль","Вакуум","Довідка"};
  PropertySheet[] all=Arrays.copyOf(inherited,inherited.length+titles.length);
  for(int i=0;i<titles.length;i++){
   final int index=i;
   all[inherited.length+i]=new PropertySheet(){
    public String getPropertySheetTitle(){return titles[index];}
    public JPanel getPropertySheetPanel(){
     if(rawConfig!=null)pages.configuration(rawConfig);
     return pages.dashboard().sheet(index);
    }
   };
  }
  return all;
 }
}

