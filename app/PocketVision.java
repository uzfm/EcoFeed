package eco;

import java.awt.image.BufferedImage;
import java.util.*;
import static java.lang.Math.*;

/** Local contrast, multi-scale oriented gradients and local binary patterns. */
final class PocketVision {
 record Decision(int state,double empty,double full,double separation,String reason){}
 record Maps(int w,int h,float[][] gx,float[][] gy,int[] lbp){}
 record Features(int cols,int rows,float[][] cells){}
 record Model(int width,int height,List<Features> empty,List<Features> full,double separation){}
 static int grey(int rgb){return (((rgb>>16)&255)*77+((rgb>>8)&255)*150+(rgb&255)*29)>>8;}
 static float[] blur(float[] src,int w,int h,int radius){
  float[] tmp=new float[w*h],out=new float[w*h];
  for(int y=0;y<h;y++){
   float sum=0;for(int x=-radius;x<=radius;x++)sum+=src[y*w+max(0,min(w-1,x))];
   for(int x=0;x<w;x++){tmp[y*w+x]=sum/(2*radius+1);
    sum+=src[y*w+min(w-1,x+radius+1)]-src[y*w+max(0,x-radius)];}
  }
  for(int x=0;x<w;x++){
   float sum=0;for(int y=-radius;y<=radius;y++)sum+=tmp[max(0,min(h-1,y))*w+x];
   for(int y=0;y<h;y++){out[y*w+x]=sum/(2*radius+1);
    sum+=tmp[min(h-1,y+radius+1)*w+x]-tmp[max(0,y-radius)*w+x];}
  }return out;
 }
 static Maps maps(BufferedImage im){
  int w=im.getWidth(),h=im.getHeight(),n=w*h;
  float[] raw=new float[n];for(int y=0;y<h;y++)for(int x=0;x<w;x++)raw[y*w+x]=grey(im.getRGB(x,y));
  float[] smooth=blur(raw,w,h,1),coarse=blur(smooth,w,h,5),squared=new float[n];
  for(int i=0;i<n;i++)squared[i]=smooth[i]*smooth[i];
  float[] squares=blur(squared,w,h,5),norm=new float[n];
  for(int i=0;i<n;i++)norm[i]=(smooth[i]-coarse[i])/(float)max(3,sqrt(max(0,squares[i]-coarse[i]*coarse[i])));
  float[][] gx=new float[2][n],gy=new float[2][n];
  float[] broad=blur(norm,w,h,2);
  for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
   int i=y*w+x;
   gx[0][i]=norm[i+1]-norm[i-1];gy[0][i]=norm[i+w]-norm[i-w];
   gx[1][i]=broad[i+1]-broad[i-1];gy[1][i]=broad[i+w]-broad[i-w];
  }
  int[] lbp=new int[n];int[] off={-w-1,-w,-w+1,1,w+1,w,w-1,-1};
  for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
   int i=y*w+x,bits=0;
   for(int k=0;k<8;k++)if(smooth[i+off[k]]>=smooth[i]+1.0f)bits|=1<<k;
   int rotated=((bits<<1)|(bits>>7))&255;
   lbp[i]=Integer.bitCount(bits^rotated)<=2?Integer.bitCount(bits):9;
  }
  return new Maps(w,h,gx,gy,lbp);
 }
 // Spatial cells retain the arrangement of edges and texture. Two gradient
 // scales capture both fine markings and the larger component boundary.
 static Features features(Maps m,int dx,int dy){
  int cols=max(2,(int)round((m.w-4)/15.)),rows=max(2,(int)round((m.h-4)/15.));
  float[][] cells=new float[cols*rows][28];
  for(int cy=0;cy<rows;cy++)for(int cx=0;cx<cols;cx++){
   float[] v=cells[cy*cols+cx];int count=0;
   int x0=2+cx*(m.w-4)/cols,x1=2+(cx+1)*(m.w-4)/cols;
   int y0=2+cy*(m.h-4)/rows,y1=2+(cy+1)*(m.h-4)/rows;
   for(int yy=y0;yy<y1;yy++)for(int xx=x0;xx<x1;xx++){
    int x=max(1,min(m.w-2,xx+dx)),y=max(1,min(m.h-2,yy+dy)),i=y*m.w+x;count++;
    for(int scale=0;scale<2;scale++){
     double a=m.gx[scale][i],b=m.gy[scale][i],mag=hypot(a,b);
     double angle=atan2(b,a);if(angle<0)angle+=PI;if(angle>=PI)angle-=PI;
     double bin=angle*8/PI;int lo=(int)bin%8;double frac=bin-floor(bin);
     v[scale*8+lo]+=mag*(1-frac);v[scale*8+(lo+1)%8]+=mag*frac;
     v[26+scale]+=mag;
    }
    v[16+m.lbp[i]]++;
   }
   // Normalize each scale with a floor to retain evidence of weak edges.
   for(int scale=0;scale<2;scale++){
    double norm=0;for(int k=0;k<8;k++)norm+=v[scale*8+k]*v[scale*8+k];
    norm=sqrt(norm+4);
    for(int k=0;k<8;k++)v[scale*8+k]/=norm;
   }
   for(int k=16;k<26;k++)v[k]=(float)sqrt(v[k]/count);
   for(int k=26;k<28;k++)v[k]=(float)min(1,v[k]/(count*1.5));
  }
  return new Features(cols,rows,cells);
 }
 static double distance(Features a,Features b){
  if(a.cols!=b.cols||a.rows!=b.rows)return Double.POSITIVE_INFINITY;
  double sum=0;
  for(int i=0;i<a.cells.length;i++){
   float[] x=a.cells[i],y=b.cells[i];double grad=0,tex=0;
   for(int k=0;k<16;k++){double d=x[k]-y[k];grad+=d*d;}
   for(int k=16;k<26;k++){double d=x[k]-y[k];tex+=d*d;}
   double energy=0;for(int k=26;k<28;k++){double d=x[k]-y[k];energy+=d*d;}
   sum+=grad/4+tex/2+energy;
  }
  return sum/a.cells.length;
 }
 static double nearest(Maps query,List<Features> refs){
  double best=Double.POSITIVE_INFINITY;
  for(int dy:new int[]{-4,-2,0,2,4})for(int dx:new int[]{-4,-2,0,2,4}){
   Features q=features(query,dx,dy);
   for(Features r:refs)best=min(best,distance(q,r));
  }return best;
 }
 static BufferedImage edgePreview(BufferedImage image){
  Maps m=maps(image);int w=m.w,h=m.h;float[] mag=new float[w*h];
  float[] sorted=new float[w*h];
  for(int i=0;i<mag.length;i++){mag[i]=(float)hypot(m.gx[0][i],m.gy[0][i]);sorted[i]=mag[i];}
  Arrays.sort(sorted);double scale=max(.05,sorted[(int)(sorted.length*.95)]);
  var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int v=(int)min(255,255*mag[y*w+x]/scale);
   out.setRGB(x,y,(v<<16)|(v<<8)|v);
  }return out;
 }
 static Model model(List<BufferedImage> empty,List<BufferedImage> full,int w,int h){
  List<Features> e=new ArrayList<>(),f=new ArrayList<>();
  for(var im:empty)if(im!=null&&im.getWidth()==w&&im.getHeight()==h&&PocketPresence.hasTexture(im))e.add(features(maps(im),0,0));
  for(var im:full)if(im!=null&&im.getWidth()==w&&im.getHeight()==h&&PocketPresence.hasTexture(im))f.add(features(maps(im),0,0));
  if(e.isEmpty()||f.isEmpty())return null;
  double sep=Double.POSITIVE_INFINITY;
  for(var a:e)for(var b:f)sep=min(sep,distance(a,b));
  return new Model(w,h,e,f,sep);
 }
 static Decision classify(BufferedImage image,Model model,int sensitivity){
  if(!PocketPresence.hasTexture(image))return new Decision(-1,0,0,0,"Кадр однорідний або відсутній");
  if(model==null||image.getWidth()<18||image.getHeight()<18||model.width()!=image.getWidth()||model.height()!=image.getHeight())
   return new Decision(-1,0,0,0,"Навчіть обидва стани з поточним розміром ROI");
  double sep=model.separation();
  Maps q=maps(image);double de=nearest(q,model.empty()),df=nearest(q,model.full());
  double margin=.18+(100-max(1,min(100,sensitivity)))*.002;
  if(sep<.025)return new Decision(-1,de,df,sep,"Контури еталонів недостатньо відрізняються. Змініть освітлення");
  if(abs(de-df)<sep*margin||min(de,df)>sep*.85)
   return new Decision(-1,de,df,sep,"Контури або текстура не дають однозначного результату");
  return new Decision(de<df?0:1,de,df,sep,"Порівняно локальні контури й текстуру");
 }
 static Decision classify(BufferedImage image,List<BufferedImage> empty,List<BufferedImage> full,int sensitivity){
  if(image==null)return new Decision(-1,0,0,0,"Кадр відсутній");
  return classify(image,model(empty,full,image.getWidth(),image.getHeight()),sensitivity);
 }
}
