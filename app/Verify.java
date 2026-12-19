package eco;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.openpnp.model.*;
import org.openpnp.machine.reference.ReferenceMachine;
import org.openpnp.spi.Nozzle;
import static eco.EcoFeed.*;
public class Verify {
 static void layout(java.awt.Container p){p.doLayout();for(var c:p.getComponents())if(c instanceof java.awt.Container v)layout(v);}
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static class Fake extends EcoFeed{
  int cursor,moves,locks;int[] frames;
  Fake(int... fs){frames=fs;}
  @Override void guard(Properties p,boolean manual){}
  @Override public void assertCalibrated(boolean feed){}
  @Override Properties settings(){Properties p=new Properties();p.setProperty("check","true");p.setProperty("auto","true");p.setProperty("after","true");p.setProperty("limit","2");return p;}
  @Override void advance(Nozzle n){moves++;}
  @Override int inspect(Properties p)throws Exception{int s=frames[cursor++];require(s>=0,"unknown");return s;}
  @Override void lock(Exception e){locks++;}
  @Override void log(String s){}
 }
 static void scenario(boolean stop,int moves,int... frames)throws Exception{
  Fake f=new Fake(frames);f.setCalibrationTrigger(EcoFeed.CalibrationTrigger.None);
  try{f.feed(null);check(!stop);}catch(Exception ex){check(stop);}
  check(f.moves==moves&&f.locks==0);
 }
 public static void main(String[] args)throws Exception{
  Path temp=Files.createTempDirectory("eco-check");Configuration.initialize(temp.toFile());
  ReferenceMachine machine=new ReferenceMachine();Configuration.get().setMachine(machine);
  machine.registerFeederClass(EcoFeed.class);check(machine.getCompatibleFeederClasses().contains(EcoFeed.class));
  EcoFeed f=new EcoFeed();f.setName("EcoFeed Test");f.setPart(new Part("R0805-1K"));machine.addFeeder(f);f.setHole1Location(xyz(10,10,-14));f.setHole2Location(xyz(14,10,-14));
  Properties templateMode=f.settings();templateMode.setProperty("template","true");
  var partCheck=f.blockingChecks(templateMode).stream().filter(c->c.name().equals("Деталь")).findFirst().orElseThrow();
  partCheck.test().run();
  Part assigned=f.getPart();f.setPart(null);
  try{partCheck.test().run();throw new AssertionError("Missing part accepted");}
  catch(Exception expected){}finally{f.setPart(assigned);}
  System.out.println("Template with assigned part can feed; missing part rejected");
  var legacyCorrection=f.getPickOffsetCorrection();check(!legacyCorrection.isEnabled());
  legacyCorrection.setEnabled(true);legacyCorrection.addOffset(xyz(1,2,0));
  check(!f.getPickOffsetCorrection().isEnabled());
  System.out.println("Legacy pick offset correction disabled OK");
  Files.createDirectories(f.dir());
  Files.writeString(f.dir().resolve("STOP"),"Test: camera offset 0.42 mm");
  String report=f.blockingReport();
  check(report.contains("Test: camera offset 0.42 mm")&&report.contains("Дозвіл подачі"));
  SwingUtilities.invokeAndWait(()->{
   try{
    Dashboard d=new Dashboard(f);d.clearStop();
    check(d.console.getText().contains("Test: camera offset 0.42 mm"));
    check(d.console.getText().contains("Перевірка EcoFeed"));
   }catch(Exception ex){throw new RuntimeException(ex);}
  });
  check(!Files.exists(f.dir().resolve("STOP")));
  System.out.println("Blocking report and manual STOP reset OK");
  Files.writeString(f.dir().resolve("settings.ini"),"surface=-10\ndepth=1\nclearance=0\n");
  Properties p=f.settings();check(num(p,"feedZ")==-11);check(!p.containsKey("surface"));
  f.store(p);check(!f.settings().containsKey("diameter"));
  check(!on(f.settings(),"armed"));check(f.path(p,0)[2].equals(xyz(14,10,-11)));
  p.setProperty("useN1","true");
  p.setProperty("pinX","-1.2354586516282797");p.setProperty("pinY","-47");
  var pathN1=f.path(p,0);
  check(pathN1[0].getX()==10&&pathN1[0].getY()==10&&pathN1[1].getZ()==-11);
  var actual=alignN1(pathN1,xyz(9.804829,52.603609,0),xyz(.02,-.03,0),60);
  check(Math.abs(actual[1].getX()-9.824829)<.00001&&Math.abs(actual[1].getY()-52.573609)<.00001);
  check(Math.abs(actual[2].getX()-13.824829)<.00001&&actual[1].getZ()==-11&&actual[2].getRotation()==60);
  System.out.println("N1 calibrated hole, no duplicate offset OK");
  p.setProperty("pinX","0");p.setProperty("pinY","0");
  f.setPartPitch(new Length(4,LengthUnit.Millimeters));f.applyPath(p,f.path(p,0));
  check(f.getFeedSpeedPush1()==1&&f.getFeedSpeedPush2()==.2&&f.getFeedSpeedPushEnd()==1);
  check(f.getFeedMid1Location().equals(xyz(10,10,-11)));
  check(f.getActuator()==null);f.store(p);check(on(f.settings(),"useN1"));
  f.checkPeelDrive();
  var drive=new org.openpnp.machine.reference.ReferenceActuator();drive.setName("Fider");
  f.setActuator(drive);f.setActuator2(drive);f.checkPeelDrive();
  var peel=new org.openpnp.machine.reference.ReferenceActuator();peel.setName("Peel");
  f.setActuator2(peel);
  try{f.checkPeelDrive();throw new AssertionError("Separate peel actuator accepted");}
  catch(Exception expected){check(expected.getMessage().contains("Peel"));}
  f.setActuator2(null);f.checkPeelDrive();f.setActuator(null);
  System.out.println("N1 actuator checks OK: none, duplicate, distinct, primary only");
  System.out.println("N1 Simple no actuator, XYZ zero OK");
  BufferedImage centered=new BufferedImage(400,400,1);
  var paint=centered.createGraphics();paint.setColor(java.awt.Color.WHITE);paint.fillRect(0,0,400,400);
  paint.setColor(java.awt.Color.BLACK);paint.fillOval(163,163,75,75);paint.dispose();
  residual(centered,.02,.02,.35);
  if(args.length>0)for(int i=1;i<=2;i++){
   File snap=new File("xycheck-Hole"+i+".png");if(!snap.isFile())continue;
   var frame=ImageIO.read(snap);
    try{residual(frame,.01994302,.02037846,.35);throw new AssertionError("hole off-center");}
   catch(Exception e){System.out.println("Guard "+i+" "+e.getMessage());}
  }
  p.setProperty("direction","1");check(Math.abs(f.path(p,0)[2].getX()-6)<.001);
  f.setHole2Location(xyz(10,14,-14));p.setProperty("direction","2");check(Math.abs(f.path(p,0)[2].getY()-6)<.001);
  p.setProperty("direction","3");check(Math.abs(f.path(p,0)[2].getY()-14)<.001);
  System.out.println("Motion OK");
  EcoFeed modeCheck=new EcoFeed();
  modeCheck.setPartPitch(new Length(4,LengthUnit.Millimeters));
  modeCheck.setFeedPitch(new Length(4,LengthUnit.Millimeters));
  modeCheck.setFeedMultiplier(1);modeCheck.setFeedOptions(EcoFeed.FeedOptions.SkipNext);
  modeCheck.validateCycleSettings();
  modeCheck.setFeedPitch(new Length(8,LengthUnit.Millimeters));
  try{modeCheck.validateCycleSettings();throw new AssertionError();}catch(Exception expected){
   check(expected.getMessage().contains("крок деталі")&&expected.getMessage().contains("8.000"));
  }
  Properties limits=f.settings();limits.setProperty("distance","4");limits.setProperty("maxShift","1");
  limits.setProperty("strokeLimit","0.5");visionLimits(limits);
  limits.setProperty("strokeLimit","2");
  try{visionLimits(limits);throw new AssertionError();}catch(Exception expected){check(expected.getMessage().contains("Макс. поправка протяжки"));}
  System.out.println("Vision limits and feed mode diagnostics OK");
  var h1=xyz(10,20,0);var h2=xyz(14,20,0);
  var pair=matchHoles(java.util.List.of(xyz(6.1,19.9,0),xyz(10.1,19.9,0),xyz(14.1,19.9,0),xyz(18.1,19.9,0)),h1,h2,.35);
  check(Math.abs(pair.first().getX()-10.1)<.00001&&Math.abs(pair.second().getX()-14.1)<.00001);
  try{matchHoles(java.util.List.of(xyz(14,20,0),xyz(18,20,0)),h1,h2,.35);throw new AssertionError();}
  catch(Exception expected){}
  var recorded1=xyz(9.99766,52.593841,0);var recorded2=xyz(14.4511,52.593841,0);
  var afterStroke=matchHoles(java.util.List.of(xyz(5.83,51.99,0),xyz(9.83,51.99,0),
   xyz(9.87,52.01,0),xyz(13.83,51.99,0),xyz(17.83,51.99,0)),recorded1,recorded2,1);
  check(Math.abs(afterStroke.first().getX()-9.83)<.001&&Math.abs(afterStroke.second().getX()-13.83)<.001);
  try{matchHoles(java.util.List.of(xyz(9.8,20,0),xyz(10.2,20,0),xyz(13.8,20,0),xyz(14.2,20,0)),h1,h2,.35);throw new AssertionError();}
  catch(Exception expected){}
  System.out.println("Hole matching: offset, adjacent rows and ambiguity OK");
  var origin=xyz(10,20,0);
  check(Math.abs(feedbackCorrection(origin,xyz(9.8,20,0),1,0,4,0,.5,1)-.2)<.0001);
  check(Math.abs(feedbackCorrection(origin,xyz(14.2,20,0),1,0,4,0,.5,1)+.2)<.0001);
  check(Math.abs(feedbackCorrection(origin,xyz(10,20,0),1,0,4,.3,.5,1)-.3)<.0001);
  check(feedbackCorrection(origin,xyz(9,20,0),1,0,4,0,.5,.5)==.5);
  check(feedbackCorrection(origin,xyz(9,20,0),1,0,4,0,0,1)==0);
  check(feedbackCorrection(origin,xyz(9.8,20.6,0),1,0,4,0,.5,.5)==0);
  var route=extendRoute(new Location[]{xyz(0,0,0),xyz(0,0,-22),xyz(-4,0,-22),xyz(-4,0,0)},.3);
  check(Math.abs(route[2].getX()+4.3)<.0001&&route[2].getZ()==-22&&route[3].getZ()==0);
  System.out.println("Bounded next-stroke feedback OK");
  var initial=new Holes(xyz(10,20,0),xyz(14,20,0));
  var under=new Holes(xyz(9.8,20,0),xyz(13.8,20,0));
  var measured=strokeMeasurement(initial,under,1,0,4,0,1);
  check(Math.abs(measured.measured()-3.8)<.0001&&Math.abs(measured.suggested()-.2)<.0001);
  var over=new Holes(xyz(10.15,20,0),xyz(14.15,20,0));
  measured=strokeMeasurement(initial,over,1,0,4,.2,1);
  check(Math.abs(measured.suggested()-.05)<.0001);
  measured=strokeMeasurement(initial,over,-1,0,4,0,1);
  check(Math.abs(measured.suggested()-.15)<.0001);
  try{strokeMeasurement(initial,new Holes(xyz(10,22,0),xyz(14,22,0)),1,0,4,0,1);throw new AssertionError();}
  catch(Exception expected){}
  try{strokeMeasurement(initial,new Holes(xyz(11.9,20,0),xyz(15.9,20,0)),1,0,4,0,1);throw new AssertionError();}
  catch(Exception expected){}
  System.out.println("Calibrated stroke phase, direction and ambiguity OK");
  var exposed=pocketShift(xyz(10,20,0),xyz(10,16,0),3,4);
  check(exposed.getX()==0&&exposed.getY()==-12&&exposed.getZ()==0);
  exposed=pocketShift(xyz(10,20,0),xyz(14,20,0),0,4);
  check(exposed.getX()==0&&exposed.getY()==0);
  System.out.println("Exposed pocket positions OK");
  for(boolean exposedFirst:new boolean[]{true,false}){
   Fake feeder=new Fake(0,1){
    @Override boolean selectExposedPocket(Properties p){return exposedFirst;}
   };
   Properties mode=feeder.settings();mode.setProperty("newFeeder","true");
   boolean advanced=feeder.cycle(null,mode,false);
   check(advanced!=exposedFirst&&feeder.moves==(exposedFirst?0:1));
  }
  System.out.println("Exposed pockets precede normal feed OK");
  check("R0805-1K".equals(LabelReview.recognizedId("OCR    1K\nPart ID    R0805-1K")));
  check(LabelReview.recognizedId("Part ID    R0805-1K\nПеревірте символи на фото.")==null);
  check(LabelReview.recognizedId("Part ID    немає однозначного збігу")==null);
  System.out.println("EcoFeed label review: exact IDs and uncertain OCR OK");
  var emptySample=new BufferedImage(40,30,BufferedImage.TYPE_INT_RGB);
  var fullSample=new BufferedImage(40,30,BufferedImage.TYPE_INT_RGB);
  var searchFrame=new BufferedImage(56,46,BufferedImage.TYPE_INT_RGB);
  var random=new Random(17);
  for(int y=0;y<30;y++)for(int x=0;x<40;x++){
   emptySample.setRGB(x,y,0xdddddd);
   fullSample.setRGB(x,y,random.nextInt(0x777777));
  }
  for(int y=0;y<46;y++)for(int x=0;x<56;x++)searchFrame.setRGB(x,y,random.nextInt(0xffffff));
  var painter=searchFrame.createGraphics();painter.drawImage(fullSample,8+3,8-2,null);painter.dispose();
  var shifted=PocketSearch.find(searchFrame,emptySample,fullSample,85,6,6);
  check(shifted.state()==1&&shifted.dx()==3&&shifted.dy()==-2);
  painter=searchFrame.createGraphics();painter.drawImage(emptySample,8-2,8+1,null);painter.dispose();
  var vacant=PocketSearch.find(searchFrame,emptySample,fullSample,85,6,6);
  check(vacant.state()==0);
  System.out.println("Shifted pocket templates OK");
  var xml=Configuration.createSerializer();File file=temp.resolve("machine.xml").toFile();xml.write(machine,file);
  var restored=xml.read(ReferenceMachine.class,file);check(restored.getFeeders().get(0) instanceof EcoFeed);
  System.out.println("XML and registration OK");
  var a=new BufferedImage(32,32,1);var b=new BufferedImage(32,32,1);var c=new BufferedImage(32,32,1);
  for(int y=0;y<32;y++)for(int x=0;x<32;x++){b.setRGB(x,y,0xffffff);c.setRGB(x,y,0x888888);}
  check(classify(a,a,b,85)==0&&classify(b,a,b,85)==1&&classify(c,a,b,85)==-1&&classify(a,a,a,85)==-1);
  scenario(false,0,1);scenario(false,1,0,1);scenario(true,1,0,0);scenario(true,0,-1);
  for(boolean manual:new boolean[]{false,true}){
   Fake full=new Fake(1);Properties mode=full.settings();
   mode.setProperty("check","false");mode.setProperty("auto","false");mode.setProperty("after","false");
   check(!full.cycle(null,mode,manual)&&full.moves==0);
   Fake empty=new Fake(0,1);
   check(empty.cycle(null,mode,manual)&&empty.moves==1&&empty.cursor==2);
   Fake retry=new Fake(0,0,0,1);
   try{retry.cycle(null,mode,manual);throw new AssertionError();}catch(Exception expected){}
   check(retry.moves==1&&retry.locks==0);
   check(retry.cycle(null,mode,manual)&&retry.moves==2&&retry.locks==0);
   Fake unknown=new Fake(-1);
   try{unknown.cycle(null,mode,manual);throw new AssertionError();}catch(Exception expected){}
   check(unknown.moves==0&&unknown.locks==0);
   System.out.println("Conditional feed and retry without STOP OK, manual="+manual);
  }
  Fake skipped=new Fake(1,0,0,1);
  skipped.setFeedOptions(EcoFeed.FeedOptions.SkipNext);
  check(!skipped.cycle(null,skipped.settings(),false)&&skipped.moves==0&&skipped.getFeedOptions()==EcoFeed.FeedOptions.Normal);
  skipped.setFeedOptions(EcoFeed.FeedOptions.SkipNext);
  try{skipped.cycle(null,skipped.settings(),false);throw new AssertionError();}catch(Exception expected){}
  check(skipped.getFeedOptions()==EcoFeed.FeedOptions.Normal);
  check(skipped.cycle(null,skipped.settings(),false)&&skipped.moves==1);
  System.out.println("SkipNext consumed once; normal feed resumes");
  check(recoverableVisionStop("java.lang.Exception: Перевірка кишені після протяжки • Порожньо після протяжки."));
  check(!recoverableVisionStop("java.lang.Exception: motion failure"));
  var dummy=(Nozzle)java.lang.reflect.Proxy.newProxyInstance(Nozzle.class.getClassLoader(),new Class[]{Nozzle.class},(proxy,mth,arguments)->{
   if(mth.getName().equals("getPart"))return null;
   throw new AssertionError("unexpected "+mth);
  });
  for(int state:new int[]{1,0,-1}){
   Fake trial=new Fake(state){
    @Override Nozzle n1(){return dummy;}
    @Override public void assertCalibrated(boolean feed){}
    @Override public Location getPickLocation(){return xyz(11,49,-17);}
   };
   var flag=EcoFeed.class.getDeclaredField("pickOnly");flag.setAccessible(true);
   var ctx=(ThreadLocal<Properties>)flag.get(trial);ctx.set(trial.settings());
   try{trial.feed(dummy);check(state==1);}catch(Exception e){check(state!=1);}finally{ctx.remove();}
   check(trial.cursor==1&&trial.moves==0&&trial.locks==0);
  }
  System.out.println("Pick only: full, empty, uncertain, zero advances OK");
  System.out.println("Pocket and feed logic OK");
  if(args.length>0){var img=ImageIO.read(new File(args[0]));System.out.println(Arrays.toString(Optics.find(img,.01994302,.02037846)));ImageIO.write(img,"png",new File("eco_overlay.png"));}
  javax.swing.SwingUtilities.invokeAndWait(()->{Dashboard dash=new Dashboard(f);for(int n=0;n<dash.inputs.length;n++)if(KEYS[n]!=null)check(dash.inputs[n].getToolTipText()!=null);
    check(KEYS[7]==null&&dash.inputs[7]==null);
    dash.motionTool.setSelectedItem(Dashboard.NO_TOOL);check(!on(dash.current(),"useN1"));
    dash.motionTool.setSelectedItem(Dashboard.N1_TOOL);check(on(dash.current(),"useN1"));
    check(dash.zPreview.getText().contains("-11.000"));
    check(dash.manualPin.size()==2&&dash.manualPin.stream().noneMatch(java.awt.Component::isEnabled));
    try{
     dash.set(f.settings());
     var settings=f.settings();settings.setProperty("direction","3");
     var q=f.path(settings,0);var sim=new StrokePreview(q,settings);
     for(int t=0;t<4;t++)check(sim.at(100*t).getLinearDistanceTo(q[t])<.0001);
     sim.setSize(590,300);layout(sim);sim.progress.setValue(150);
     if(args.length>0){BufferedImage snap=new BufferedImage(590,300,1);sim.printAll(snap.getGraphics());ImageIO.write(snap,"png",new File("stroke-test.png"));}
    }catch(Exception e){throw new RuntimeException(e);}
    dash.setSize(880,550);layout(dash);
    if(args.length>0)try{
     BufferedImage shot=new BufferedImage(dash.getWidth(),dash.getHeight(),1);dash.printAll(shot.getGraphics());ImageIO.write(shot,"png",new File("eco_ui.png"));
    }catch(Exception ex){throw new RuntimeException(ex);}});System.out.println("Dashboard OK");
  if(args.length>1){
   String original=Files.readString(Path.of(args[1]));
   String body=original.substring(original.indexOf("<machine "),original.lastIndexOf("</machine>")+10);
   String modified=body.replaceFirst("org.openpnp.machine.reference.feeder.ReferencePushPullFeeder","eco.EcoFeed");
   ReferenceMachine copy=xml.read(ReferenceMachine.class,modified);
   check(copy.getFeeders().stream().anyMatch(v->v instanceof EcoFeed));
   xml.write(copy,file);
   check(xml.read(ReferenceMachine.class,file).getFeeders().size()==copy.getFeeders().size());
   System.out.println("Actual profile roundtrip OK: "+copy.getFeeders().size());
  }
  System.exit(0);
 }
}



