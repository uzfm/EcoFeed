package eco;

import java.awt.image.BufferedImage;
import static java.lang.Math.*;
import static eco.EcoFeed.*;

final class PocketSearch {
 record Match(int state,int dx,int dy,BufferedImage image,String reason){}
 record Peak(double error,int dx,int dy){}
 static BufferedImage patch(BufferedImage frame,int w,int h,int dx,int dy){
  int x=(frame.getWidth()-w)/2+dx,y=(frame.getHeight()-h)/2+dy;
  return frame.getSubimage(x,y,w,h);
 }
 static Peak better(Peak old,double error,int dx,int dy){
  if(error<old.error()-1e-8 || abs(error-old.error())<1e-8&&dx*dx+dy*dy<old.dx()*old.dx()+old.dy()*old.dy())
   return new Peak(error,dx,dy);
  return old;
 }
 static Peak scan(BufferedImage frame,BufferedImage template,int maxX,int maxY)throws Exception{
  int w=template.getWidth(),h=template.getHeight();
  Peak best=new Peak(error(patch(frame,w,h,0,0),template),0,0);
  int step=max(1,min(maxX,maxY)/4);
  for(int y=-maxY;y<=maxY;y+=step)for(int x=-maxX;x<=maxX;x+=step)
   best=better(best,error(patch(frame,w,h,x,y),template),x,y);
  int cx=best.dx(),cy=best.dy();
  for(int y=max(-maxY,cy-step);y<=min(maxY,cy+step);y++)
   for(int x=max(-maxX,cx-step);x<=min(maxX,cx+step);x++)
    best=better(best,error(patch(frame,w,h,x,y),template),x,y);
  return best;
 }
 static Match find(BufferedImage frame,BufferedImage empty,BufferedImage full,int threshold,int maxX,int maxY)throws Exception{
  require(empty.getWidth()==full.getWidth()&&empty.getHeight()==full.getHeight(),"Розміри еталонів різні");
  int w=empty.getWidth(),h=empty.getHeight();
  require(maxX>=0&&maxY>=0&&frame.getWidth()>=w+2*maxX&&frame.getHeight()>=h+2*maxY,
   "Ділянка пошуку виходить за межі кадру");
  Peak e=scan(frame,empty,maxX,maxY),f=scan(frame,full,maxX,maxY);
  Peak winner=e.error()<f.error()?e:f;
  BufferedImage image=patch(frame,w,h,winner.dx(),winner.dy());
  int state=classify(image,empty,full,threshold);
  double separation=error(empty,full);
  String reason=state<0?"Збіг з еталонами недостатній":"Збіг підтверджено";
  if(abs(e.error()-f.error())<separation*.35){state=-1;reason="Еталони деталі й порожньої кишені дають близькі оцінки";}
  // A minimum on the search boundary may indicate a larger displacement.
  if(state>=0&&(maxX>0&&abs(winner.dx())==maxX||maxY>0&&abs(winner.dy())==maxY)){
   double center=error(patch(frame,w,h,0,0),state==1?full:empty);
   if(center-winner.error()>max(3,separation*.08)){state=-1;reason="Найкращий збіг на межі радіуса пошуку";}
  }
  return new Match(state,winner.dx(),winner.dy(),image,reason);
 }
}
