package eco;

import java.awt.image.BufferedImage;
import java.util.*;
import static java.lang.Math.*;

/** Detect foreground in an approximate pocket ROI using the learned empty background. */
final class PocketPresence {
 record Result(int state,double foreground,double region,double tolerance,String reason){}
 record Comparison(int state,double emptyDistance,double fullDistance,double separation,String reason){}
 static double[][] distribution(BufferedImage im){
  double[][] hist=new double[3][256];double n=(double)im.getWidth()*im.getHeight();
  for(int y=0;y<im.getHeight();y++)for(int x=0;x<im.getWidth();x++){
   int c=im.getRGB(x,y);for(int j=0;j<3;j++)hist[j][channel(c,16-8*j)]++;
  }
  for(int j=0;j<3;j++){double sum=0;for(int k=0;k<256;k++){sum+=hist[j][k];hist[j][k]=sum/n;}}
  return hist;
 }
 static double distributionDistance(double[][] a,double[][] b){
  double d=0;for(int j=0;j<3;j++)for(int k=0;k<256;k++)d+=abs(a[j][k]-b[j][k]);return d/3;
 }
 // Compare colour distributions, independent of the position, size or text
 // of the component within the approximate pocket ROI.
 static Comparison compare(BufferedImage image,BufferedImage empty,BufferedImage full,int confidence){
  if(!hasTexture(image)||!hasTexture(empty)||!hasTexture(full))
   return new Comparison(-1,0,0,0,"Потрібні чіткі кадри та два еталони");
  boolean sameFull= image.getWidth()==full.getWidth()&&image.getHeight()==full.getHeight();
  boolean rotatedFull=image.getWidth()==full.getHeight()&&image.getHeight()==full.getWidth();
  if(image.getWidth()!=empty.getWidth()||image.getHeight()!=empty.getHeight()||!(sameFull||rotatedFull))
   return new Comparison(-1,0,0,0,"Розмір ROI змінився. Навчіть порожню та заповнену кишені повторно");
  var e=distribution(empty);var f=distribution(full);var c=distribution(image);
  double sep=distributionDistance(e,f),de=distributionDistance(c,e),df=distributionDistance(c,f);
  if(sep<20)return new Comparison(-1,de,df,sep,"Еталони погано відрізняються. Перевірте освітлення та навчання");
  double tolerance=.20+(100-max(1,min(100,confidence)))*.004;
  if(de<=sep*tolerance&&df>=sep*.65)
   return new Comparison(0,de,df,sep,"Розподіл кольорів відповідає порожній кишені");
  if(df<=sep*.40&&de>=sep*.60)
   return new Comparison(1,de,df,sep,"Розподіл кольорів відповідає деталі");
  return new Comparison(-1,de,df,sep,"Кадр не відповідає однозначно жодному еталону");
 }
 static int bin(int r,int g,int b){return ((r>>4)<<8)|((g>>4)<<4)|(b>>4);}
 static int channel(int rgb,int shift){return rgb>>shift&255;}
 static int quantile(int[] hist,double q){
  int n=0;for(int v:hist)n+=v;
  int sum=0;for(int i=0;i<256;i++){sum+=hist[i];if(sum>=ceil(n*q))return i;}
  return 255;
 }
 static int[] brightness(BufferedImage im,int shift){
  int[] h=new int[256];
  for(int y=0;y<im.getHeight();y++)for(int x=0;x<im.getWidth();x++)h[channel(im.getRGB(x,y),shift)]++;
  return h;
 }
 static double colourDistance(int r,int g,int b,int c){
  int dr=r-channel(c,16),dg=g-channel(c,8),db=b-channel(c,0);
  return sqrt((dr*dr+dg*dg+db*db)/3.);
 }
 static boolean hasTexture(BufferedImage im){
  if(im==null||im.getWidth()<8||im.getHeight()<8)return false;
  int lo=255,hi=0;double sum=0,sum2=0;int n=0;
  for(int y=0;y<im.getHeight();y++)for(int x=0;x<im.getWidth();x++){
   int c=im.getRGB(x,y),v=(channel(c,16)+2*channel(c,8)+channel(c,0))/4;
   lo=min(lo,v);hi=max(hi,v);sum+=v;sum2+=v*v;n++;
  }
  return hi-lo>=8&&sum2/n-(sum/n)*(sum/n)>=4;
 }
 record Alignment(int dx,int dy,int[] shift,double error){}
 // Find a small translation and exposure change using the most consistent
 // background pixels. The component can occupy part of the search region.
 static Alignment align(BufferedImage image,BufferedImage empty){
  int w=image.getWidth(),h=image.getHeight();Alignment best=null;
  for(int dy=-3;dy<=3;dy++)for(int dx=-3;dx<=3;dx++){
   int[][] hist=new int[3][511];int n=0;
   for(int y=4;y<h-4;y+=2)for(int x=4;x<w-4;x+=2){
    int a=image.getRGB(x,y),b=empty.getRGB(x+dx,y+dy);
    for(int j=0;j<3;j++){int s=16-8*j;hist[j][channel(a,s)-channel(b,s)+255]++;}n++;
   }
   if(n==0)continue;
   int[] shift=new int[3];
   for(int j=0;j<3;j++){int k=0,total=0;while(k<510&&(total+=hist[j][k])<(n+1)/2)k++;
    shift[j]=max(-20,min(20,k-255));}
   int[] errors=new int[256];
   for(int y=4;y<h-4;y+=2)for(int x=4;x<w-4;x+=2){
    int a=image.getRGB(x,y),b=empty.getRGB(x+dx,y+dy),e=0;
    for(int j=0;j<3;j++){int s=16-8*j;e+=abs(channel(a,s)-shift[j]-channel(b,s));}
    errors[min(255,e/3)]++;
   }
   int need=max(1,(int)(n*.65)),used=0;double error=0;
   for(int k=0;k<256&&used<need;k++){int take=min(errors[k],need-used);error+=take*k;used+=take;}
   error=error/need+.08*(abs(dx)+abs(dy));
   if(best==null||error<best.error())best=new Alignment(dx,dy,shift,error);
  }
  return best;
 }
 static Result analyze(BufferedImage image,BufferedImage empty,int confidence){
  if(!hasTexture(image)||!hasTexture(empty))
   return new Result(-1,0,0,0,"Кадр однорідний або відсутній. Перевірте камеру й освітлення");
  if(image.getWidth()!=empty.getWidth()||image.getHeight()!=empty.getHeight())
   return new Result(-1,0,0,0,"Розмір ROI змінився. Повторіть навчання порожньої кишені");
  return analyzeAligned(image,empty,confidence);
 }
 static Result analyzeAligned(BufferedImage image,BufferedImage empty,int confidence){
  int w=image.getWidth(),h=image.getHeight(),size=w*h;
  if(w<10||h<10)return new Result(-1,0,0,0,"Замала ROI");
  Alignment a=align(image,empty);
  if(a==null)return new Result(-1,0,0,0,"Не вдалося сумістити еталон");
  double tolerance=20+(100-max(0,min(100,confidence)))*.10;
  boolean[] raw=new boolean[size],mask=new boolean[size];
  for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
   int c=image.getRGB(x,y);
   int r=channel(c,16)-a.shift()[0],g=channel(c,8)-a.shift()[1],b=channel(c,0)-a.shift()[2];
   double nearest=Double.POSITIVE_INFINITY;
   for(int yy=max(0,y+a.dy()-1);yy<=min(h-1,y+a.dy()+1);yy++)
    for(int xx=max(0,x+a.dx()-1);xx<=min(w-1,x+a.dx()+1);xx++)
     nearest=min(nearest,colourDistance(r,g,b,empty.getRGB(xx,yy)));
   raw[y*w+x]=nearest>tolerance;
  }
  return classify(raw,mask,w,h,size,tolerance,confidence);
 }
 // Legacy palette analysis retained for comparison during offline diagnostics.
 static Result analyzePalette(BufferedImage image,BufferedImage empty,int confidence){
  int w=image.getWidth(),h=image.getHeight(),size=w*h;
  if(w<8||h<8||empty==null)return new Result(-1,0,0,0,"Потрібен еталон порожньої кишені та достатня ROI");
  // The palette describes background colours only. No component dimensions,
  // orientation, printed text or silhouette are used.
  int[] count=new int[4096];long[][] sums=new long[3][4096];
  for(int y=0;y<empty.getHeight();y++)for(int x=0;x<empty.getWidth();x++){
   int c=empty.getRGB(x,y),r=channel(c,16),g=channel(c,8),b=channel(c,0),k=bin(r,g,b);
   count[k]++;sums[0][k]+=r;sums[1][k]+=g;sums[2][k]+=b;
  }
  var palette=new ArrayList<double[]>();
  for(int k=0;k<count.length;k++)if(count[k]>0)
   palette.add(new double[]{sums[0][k]/(double)count[k],sums[1][k]/(double)count[k],sums[2][k]/(double)count[k]});
  double[] distances=new double[4096];
  for(int k=0;k<4096;k++){
   double r=(k>>8)*16+7.5,g=((k>>4)&15)*16+7.5,b=(k&15)*16+7.5,best=Double.POSITIVE_INFINITY;
   for(double[] c:palette)best=min(best,sqrt(((r-c[0])*(r-c[0])+(g-c[1])*(g-c[1])+(b-c[2])*(b-c[2]))/3));
   distances[k]=best;
  }
  // Ignore small exposure changes measured in the brightest background pixels.
  int[] shifts=new int[3];
  for(int j=0;j<3;j++){
   int shift=16-8*j;
   shifts[j]=quantile(brightness(image,shift),.98)-quantile(brightness(empty,shift),.98);
  }
  double tolerance=20+(100-max(0,min(100,confidence)))*.10;
  boolean[] raw=new boolean[size],mask=new boolean[size];
  for(int i=0;i<size;i++){
   int c=image.getRGB(i%w,i/w);
   int r=max(0,min(255,channel(c,16)-max(-12,min(12,shifts[0]))));
   int g=max(0,min(255,channel(c,8)-max(-12,min(12,shifts[1]))));
   int b=max(0,min(255,channel(c,0)-max(-12,min(12,shifts[2]))));
   boolean different=distances[bin(r,g,b)]>tolerance;
   // Compare with a small background neighbourhood as well. This detects
   // foreground colours that also occur elsewhere in the empty pocket.
   if(!different&&empty.getWidth()==w&&empty.getHeight()==h){
    int x=i%w,y=i/w;double nearest=Double.POSITIVE_INFINITY;
    for(int yy=max(0,y-2);yy<=min(h-1,y+2);yy++)
     for(int xx=max(0,x-2);xx<=min(w-1,x+2);xx++)
      nearest=min(nearest,colourDistance(r,g,b,empty.getRGB(xx,yy)));
    different=nearest>tolerance+5;
   }
   raw[i]=different;
  }
  return classify(raw,mask,w,h,size,tolerance,confidence);
 }
 static Result classify(boolean[] raw,boolean[] mask,int w,int h,int size,double tolerance,int confidence){
  // A majority filter removes isolated sensor noise.
  for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
   int votes=0;for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++)if(raw[(y+j)*w+x+i])votes++;
   mask[y*w+x]=votes>=5;
  }
  int total=0,largest=0;int[] queue=new int[size];
  for(boolean v:mask)if(v)total++;
  for(int i=0;i<size;i++)if(mask[i]){
   int n=1;queue[0]=i;mask[i]=false;
   for(int j=0;j<n;j++){
    int k=queue[j],x=k%w,y=k/w;
    if(x>0&&mask[k-1]){mask[k-1]=false;queue[n++]=k-1;}
    if(x+1<w&&mask[k+1]){mask[k+1]=false;queue[n++]=k+1;}
    if(y>0&&mask[k-w]){mask[k-w]=false;queue[n++]=k-w;}
    if(y+1<h&&mask[k+w]){mask[k+w]=false;queue[n++]=k+w;}
   }
   largest=max(largest,n);
  }
  double fraction=total/(double)size,region=largest/(double)size;
  // Small differences remain after aligning a different empty pocket.
  // Keep this noise band separate from positive evidence of a component.
  double emptyNoise=max(8./size,.04);
  double minRegion=max(16./size,.08+(85-max(1,min(100,confidence)))*.0004);
  if(fraction<=emptyNoise&&region<=emptyNoise*.875)
   return new Result(0,fraction,region,tolerance,"Відмінності в межах шуму порожньої кишені");
  if(region>=minRegion&&fraction<.93)
   return new Result(1,fraction,region,tolerance,"У ROI є виразна зв’язна область, відмінна від фону");
  return new Result(-1,fraction,region,tolerance,"Відмінності між шумом фону та впевненим виявленням деталі");
 }
}
