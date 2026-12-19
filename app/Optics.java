package eco;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;
import static eco.EcoFeed.require;
class Optics {
 record Dot(double x,double y,double diameter){}
 /** Detect the circular perforations across the frame before choosing a reference pair. */
 static List<Dot> findAll(BufferedImage image,double sx,double sy)throws Exception{
  require(Double.isFinite(sx)&&Double.isFinite(sy)&&sx>0&&sy>0,"Перевірте масштаб камери");
  nu.pattern.OpenCV.loadLocally();
  int w=image.getWidth(),h=image.getHeight(),scaledH=(int)round(h*sy/sx);
  require(scaledH>0&&scaledH<12000&&w>0&&.75/sx>=5,"Недостатній масштаб для пошуку отворів");
  byte[] pixels=new byte[w*h];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int rgb=image.getRGB(x,y);
   pixels[y*w+x]=(byte)((77*(rgb>>16&255)+150*(rgb>>8&255)+29*(rgb&255))>>8);
  }
  var raw=new org.opencv.core.Mat(h,w,org.opencv.core.CvType.CV_8UC1);
  var square=new org.opencv.core.Mat();var blurred=new org.opencv.core.Mat();var found=new org.opencv.core.Mat();
  try{
   raw.put(0,0,pixels);
   if(scaledH==h)raw.copyTo(square);
   else org.opencv.imgproc.Imgproc.resize(raw,square,new org.opencv.core.Size(w,scaledH));
   org.opencv.imgproc.Imgproc.medianBlur(square,blurred,5);
   double radius=.75/sx;
   org.opencv.imgproc.Imgproc.HoughCircles(blurred,found,org.opencv.imgproc.Imgproc.HOUGH_GRADIENT,
    1,Math.max(12,1.7/sx),70,Math.max(18,radius*.8),
    Math.max(3,(int)floor(radius*.78)),(int)ceil(radius*1.22));
   List<Dot> candidates=new ArrayList<>();
   for(int i=0;i<found.cols();i++){
    double[] c=found.get(0,i);if(c==null||c.length<3)continue;
    candidates.add(new Dot(c[0],c[1]*h/scaledH,2*c[2]*sx));
   }
   // Keep circles belonging to a perforation row with an adjacent 4 mm pitch.
   List<Dot> row=new ArrayList<>();
   for(Dot a:candidates)if(candidates.stream().anyMatch(b->b!=a&&adjacent(a,b,sx,sy)))row.add(a);
   require(row.size()>=2,"Не знайдено ряду отворів Ø1,5 мм із кроком 4 мм");
   boolean horizontal=span(row,true)*sx>=span(row,false)*sy;
   row.sort(java.util.Comparator.comparingDouble(d->horizontal?d.x():-d.y()));
   return row;
  }finally{raw.release();square.release();blurred.release();found.release();}
 }
 static double span(List<Dot> dots,boolean x){
  return dots.stream().mapToDouble(d->x?d.x():d.y()).max().orElse(0)
   -dots.stream().mapToDouble(d->x?d.x():d.y()).min().orElse(0);
 }
 static boolean adjacent(Dot a,Dot b,double sx,double sy){
  return abs(hypot((a.x()-b.x())*sx,(a.y()-b.y())*sy)-4)<=.55;
 }
 record Pair(int first,int second,int selected){}
 static Pair referencePair(List<Dot> dots,int selected,double sx,double sy)throws Exception{
  require(selected>=0&&selected<dots.size(),"Виберіть отвір");
  if(selected+1<dots.size()&&adjacent(dots.get(selected),dots.get(selected+1),sx,sy))
   return new Pair(selected,selected+1,1);
  if(selected>0&&adjacent(dots.get(selected),dots.get(selected-1),sx,sy))
   return new Pair(selected-1,selected,2);
  for(int i=0;i<dots.size();i++)if(i!=selected&&adjacent(dots.get(selected),dots.get(i),sx,sy))
   return i<selected?new Pair(i,selected,2):new Pair(selected,i,1);
  throw new Exception("Для вибраного отвору немає сусіднього отвору");
 }
 static List<Dot> circles(BufferedImage im,double sx,double sy,double dia,boolean bright){
  return circles(im,sx,sy,dia,bright,false);
 }
 private static List<Dot> circles(BufferedImage im,double sx,double sy,double dia,boolean bright,boolean diagnostic){
  int w=im.getWidth(),h=im.getHeight();
  boolean[] mask=new boolean[w*h];int[] q=new int[w*h];
  for(int i=0;i<w*h;i++){
   int rgb=im.getRGB(i%w,i/w),r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
   mask[i]=bright?(r+g+b>500):r<120;
  }
  // Ignore narrow red diagnostic strokes when examining archived frames.
  for(int i=3*w+3;i<w*(h-3)-3;i++){
   int rgb=im.getRGB(i%w,i/w);
   if((rgb>>16&255)>200&&(rgb>>8&255)<65&&(rgb&255)<65)mask[i]=mask[i-3*w]&&mask[i+3*w];
  }
  List<Dot> result=new ArrayList<>();
  int[] step={-1,1,-w,w};
  for(int k=0;k<mask.length;k++){
   if(!mask[k])continue;
   mask[k]=false;q[0]=k;int n=1,left=w,right=0,top=h,bottom=0;
   for(int j=0;j<n;j++){
    int t=q[j],x=t%w,y=t/w;left=min(left,x);right=max(right,x);top=min(top,y);bottom=max(bottom,y);
    for(int d:step){
     int i=t+d;if(i>=0&&i<mask.length&&mask[i]&&abs(i%w-x)<=1){mask[i]=false;q[n++]=i;}
    }
   }
   int width=right-left+1,height=bottom-top+1;
   double a=sx*width,b=sy*height,ratio=n/(double)(width*height);
   if(left>0&&top>0&&right<w-1&&bottom<h-1&&abs(a-dia)<dia*(diagnostic?.48:.28)&&abs(b-dia)<dia*(diagnostic?.48:.28)&&abs(a-b)<dia*(diagnostic?.39:.25)&&ratio>.57&&ratio<.91)
    result.add(new Dot((left+right)/2.,(top+bottom)/2.,(a+b)/2));
  }
  return result;
 }
 /** Diagnostic only. Search several contour scales without a configured tip diameter. */
 static List<Dot> pinCandidates(BufferedImage frame,double sx,double sy){
  List<Dot> result=new ArrayList<>();
  for(double diameter:new double[]{.2,.3,.45,.65,.9,1.2,1.6,2.1}){
   for(Dot d:pinCandidates(frame,sx,sy,diameter)){
    if(hypot((d.x()-frame.getWidth()*.5)*sx,(d.y()-frame.getHeight()*.5)*sy)>1)continue;
    if(result.stream().noneMatch(a->hypot((a.x()-d.x())*sx,(a.y()-d.y())*sy)<.12))result.add(d);
   }
  }
  return result;
 }
 private static List<Dot> pinCandidates(BufferedImage frame,double sx,double sy,double diameter){
  int w=frame.getWidth(),h=frame.getHeight();
  int size=Math.min(Math.min(w,h),Math.max(64,(int)Math.ceil(6*diameter/Math.min(sx,sy))));
  int ox=(w-size)/2,oy=(h-size)/2;
  BufferedImage patch=frame.getSubimage(ox,oy,size,size);
  int[] lum=new int[size*size];int[] hist=new int[256];
  for(int i=0;i<lum.length;i++){
   int c=patch.getRGB(i%size,i/size);
   lum[i]=max(c>>16&255,max(c>>8&255,c&255));hist[lum[i]]++;
  }
  int low=0,high=255,n=0;
  while(low<255&&(n+=hist[low])<lum.length*.005)low++;
  n=0;while(high>0&&(n+=hist[high])<lum.length*.005)high--;
  List<Dot> dots=new ArrayList<>();if(high-low<15)return dots;
  BufferedImage binary=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
  for(double fraction:new double[]{.2,.45,.7}){
   for(int i=0;i<lum.length;i++)binary.setRGB(i%size,i/size,lum[i]<low+fraction*(high-low)?0:0xffffff);
   for(boolean bright:new boolean[]{false,true})
    for(Dot dot:circles(binary,sx,sy,diameter,bright,true)){
     Dot d=new Dot(dot.x+ox,dot.y+oy,dot.diameter);
     if(hypot((d.x-w*.5)*sx,(d.y-h*.5)*sy)>diameter*1.5)continue;
     if(dots.stream().noneMatch(t->hypot((t.x-d.x)*sx,(t.y-d.y)*sy)<diameter*.12))dots.add(d);
    }
  }
  return dots;
 }
 static Dot[] find(BufferedImage image,double sx,double sy)throws Exception{
  List<Dot> dots=circles(image,sx,sy,1.5,false);
  int w=image.getWidth(),h=image.getHeight();double best=Double.MAX_VALUE;
  Dot[] pair=null;
  for(Dot a:dots)for(Dot b:dots){
   double x=(b.x-a.x)*sx,y=(b.y-a.y)*sy,d=hypot(x,y);
   if(abs(d-4)>.55||(abs(x)>=abs(y)?x<0:y>0))continue;
   double quality=abs(d-4)+hypot((a.x+b.x-w)*sx,(a.y+b.y-h)*sy)*.5;
   if(quality<best){best=quality;pair=new Dot[]{a,b};}
  }
  require(pair!=null,"Не знайдено пари отворів Ø1,5 мм з кроком 4 мм");
  Graphics2D g=image.createGraphics();g.setColor(Color.GREEN);g.setStroke(new BasicStroke(3));
  for(Dot d:pair)g.drawOval((int)(d.x-.75/sx),(int)(d.y-.75/sy),(int)(1.5/sx),(int)(1.5/sy));
  g.drawLine((int)pair[0].x,(int)pair[0].y,(int)pair[1].x,(int)pair[1].y);
  g.setColor(Color.ORANGE);g.drawLine(w/2-20,h/2,w/2+20,h/2);g.drawLine(w/2,h/2-20,w/2,h/2+20);g.dispose();
  return pair;
 }
}

