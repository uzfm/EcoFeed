package eco;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import static java.lang.Math.*;

/** Regularized binary logistic regression over spatial vision features. */
final class PocketML {
 static final int FORMAT=1;
 record Model(int width,int height,double[] mean,double[] scale,double[] weights,
              double bias,int empty,int full,int correct,int tested) {}
 record Prediction(int state,double probability,String reason) {}
 static double[] vector(PocketVision.Maps maps,int dx,int dy){
  float[][] cells=PocketVision.features(maps,dx,dy).cells();
  double[] v=new double[cells.length*cells[0].length];int k=0;
  for(float[] cell:cells)for(float x:cell)v[k++]=x;
  return v;
 }
 static boolean usable(BufferedImage im,int w,int h){
  return im!=null&&im.getWidth()==w&&im.getHeight()==h&&w>=18&&h>=18&&PocketPresence.hasTexture(im);
 }
 static List<BufferedImage> unique(List<BufferedImage> input,int w,int h){
  List<BufferedImage> out=new ArrayList<>();Set<Integer> hashes=new HashSet<>();
  for(var im:input)if(usable(im,w,h)){
   int hash=1;for(int y=0;y<h;y++)for(int x=0;x<w;x++)hash=31*hash+im.getRGB(x,y);
   if(hashes.add(hash))out.add(im);
  }
  return out;
 }
 static double sigmoid(double x){return x>=0?1/(1+exp(-x)):exp(x)/(1+exp(x));}
 static double probability(Model m,double[] v){
  if(v.length!=m.weights.length)return Double.NaN;
  double z=m.bias,root=sqrt(v.length);
  for(int k=0;k<v.length;k++)z+=m.weights[k]*(v[k]-m.mean[k])/m.scale[k]/root;
  return sigmoid(z);
 }
 static Model fit(List<BufferedImage> empty,List<BufferedImage> full,int w,int h){
  List<double[]> xs=new ArrayList<>();List<Integer> ys=new ArrayList<>();
  // Small translations are used only for training. Validation uses unseen original frames.
  for(int label=0;label<=1;label++)for(var im:(label==0?empty:full)){
   var maps=PocketVision.maps(im);
   for(int[] shift:new int[][]{{0,0},{-3,0},{3,0},{0,-3},{0,3}}){
    xs.add(vector(maps,shift[0],shift[1]));ys.add(label);
   }
  }
  int n=xs.size(),d=xs.get(0).length;double[] mean=new double[d],scale=new double[d],weights=new double[d];
  for(var v:xs)for(int k=0;k<d;k++)mean[k]+=v[k]/n;
  for(var v:xs)for(int k=0;k<d;k++)scale[k]+=pow(v[k]-mean[k],2)/n;
  for(int k=0;k<d;k++)scale[k]=max(.08,sqrt(scale[k]));
  double root=sqrt(d),bias=0,reg=.01;
  for(var v:xs)for(int k=0;k<d;k++)v[k]=(v[k]-mean[k])/scale[k]/root;
  for(int epoch=0;epoch<500;epoch++){
   double[] grad=new double[d];double gb=0;
   for(int i=0;i<n;i++){
    double[] v=xs.get(i);double z=bias;
    for(int k=0;k<d;k++)z+=weights[k]*v[k];
    // Give both classes equal total weight.
    int label=ys.get(i);double err=(sigmoid(z)-label)/(2.0*5*(label==0?empty.size():full.size()));
    gb+=err;for(int k=0;k<d;k++)grad[k]+=err*v[k];
   }
   bias-=gb;
   for(int k=0;k<d;k++)weights[k]-=grad[k]+reg*weights[k];
  }
  return new Model(w,h,mean,scale,weights,bias,empty.size(),full.size(),0,0);
 }
 static Model train(List<BufferedImage> empty,List<BufferedImage> full,int w,int h){
  var e=unique(empty,w,h);var f=unique(full,w,h);
  if(e.size()<3||f.size()<3)throw new IllegalArgumentException("Потрібно щонайменше 3 різні кадри кожного класу.");
  List<BufferedImage> ev=new ArrayList<>(),fv=new ArrayList<>();
  for(int i=e.size()-1;i>=0;i-=4)ev.add(e.remove(i));
  for(int i=f.size()-1;i>=0;i-=4)fv.add(f.remove(i));
  Model validation=fit(e,f,w,h);int correct=0;
  for(var im:ev)if(probability(validation,vector(PocketVision.maps(im),0,0))<.5)correct++;
  for(var im:fv)if(probability(validation,vector(PocketVision.maps(im),0,0))>=.5)correct++;
  e.addAll(ev);f.addAll(fv);Model finalModel=fit(e,f,w,h);
  return new Model(w,h,finalModel.mean,finalModel.scale,finalModel.weights,finalModel.bias,
   e.size(),f.size(),correct,ev.size()+fv.size());
 }
 static Prediction predict(BufferedImage image,Model m,int sensitivity){
  if(m==null)return new Prediction(-1,Double.NaN,"Спочатку навчіть модель у Vision");
  if(!usable(image,m.width,m.height))return new Prediction(-1,Double.NaN,"Перевірте розмір, фокус і освітлення області");
  double p=probability(m,vector(PocketVision.maps(image),0,0));
  // Probability is a model score, not a measured accuracy.
  double threshold=.55+(100-max(1,min(100,sensitivity)))*.002;
  int state=p>=threshold?1:p<=1-threshold?0:-1;
  return new Prediction(state,p,state<0?"Модель не впевнена":"Результат навченої логістичної моделі");
 }
 static void write(java.nio.file.Path path,Model m)throws IOException{
  var tmp=path.resolveSibling(path.getFileName()+".tmp");
  try(var out=new DataOutputStream(new BufferedOutputStream(java.nio.file.Files.newOutputStream(tmp)))){
   out.writeInt(FORMAT);out.writeInt(m.width);out.writeInt(m.height);out.writeInt(m.weights.length);
   out.writeInt(m.empty);out.writeInt(m.full);out.writeInt(m.correct);out.writeInt(m.tested);out.writeDouble(m.bias);
   for(double[] v:new double[][]{m.mean,m.scale,m.weights})for(double x:v)out.writeDouble(x);
  }
  java.nio.file.Files.move(tmp,path,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
 }
 static Model read(java.nio.file.Path path)throws IOException{
  try(var in=new DataInputStream(new BufferedInputStream(java.nio.file.Files.newInputStream(path)))){
   if(in.readInt()!=FORMAT)throw new IOException("Невідома версія моделі");
   int w=in.readInt(),h=in.readInt(),d=in.readInt(),e=in.readInt(),f=in.readInt(),c=in.readInt(),t=in.readInt();
   if(d<1||d>100000||w<18||h<18)throw new IOException("Некоректна модель");
   double bias=in.readDouble();double[][] a=new double[3][d];
   for(var v:a)for(int k=0;k<d;k++)v[k]=in.readDouble();
   return new Model(w,h,a[0],a[1],a[2],bias,e,f,c,t);
  }
 }
}
