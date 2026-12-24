package cn.noflowerzzk.miningrhythms.core;

import java.util.*;
import static cn.noflowerzzk.miningrhythms.core.Model.*;

/** Arc-length paths shared by rendering, replay judgment and osu import. No game dependencies. */
public final class SliderGeometry {
    private SliderGeometry(){}
    public record TurnCue(double progress,int time,int remaining){}
    /** Only actual turns before a possibly shortened tail are announced. */
    public static TurnCue nextTurn(Note n,int time){
        if(!n.slider()||time>=n.tail())return null;
        double duration=n.path().spanDuration();
        int total=Math.min(n.path().spans()-1,(int)Math.ceil((n.tail()-n.time())/duration-1e-9)-1);
        int span=(int)Math.floor(Math.max(0,time-n.time())/duration);
        if(span>=total)return null;
        return new TurnCue((span&1)==0?1:0,(int)Math.ceil(n.time()+(span+1)*duration),total-span);
    }
    public static double progress(Note n,int time){
        double span=Math.clamp((Math.min(time,n.tail())-n.time())/n.path().spanDuration(),0,n.path().spans());
        int index=Math.min(n.path().spans()-1,(int)Math.floor(span));
        double fraction=span-index;return (index&1)==0?fraction:1-fraction;
    }
    public static PathPoint position(Note n,int time){
        if(!n.slider())return new PathPoint(n.x(),n.z());
        var points=n.path().points();double scaled=progress(n,time)*(points.size()-1);int index=Math.min(points.size()-2,(int)Math.floor(scaled));
        return lerp(points.get(index),points.get(index+1),scaled-index);
    }
    private static PathPoint lerp(PathPoint a,PathPoint b,double t){return new PathPoint(a.x()+(b.x()-a.x())*t,a.z()+(b.z()-a.z())*t);}
    private static double distance(PathPoint a,PathPoint b){return Math.hypot(a.x()-b.x(),a.z()-b.z());}
    private static void append(List<PathPoint> out,PathPoint p){if(out.isEmpty()||distance(out.getLast(),p)>1e-7)out.add(p);if(out.size()>16384)throw new IllegalArgumentException("滑条曲线过于复杂");}
    public static SliderPath fromOsu(double x,double y,String curve,double length,int spans,double spanDuration){
        String[] fields=curve.split("\\|");if(fields.length<2||fields.length>257||!Set.of("L","B","P","C").contains(fields[0])||!Double.isFinite(length)||length<=0||length>20000)throw new IllegalArgumentException("滑条路径无效");
        var control=new ArrayList<PathPoint>();control.add(new PathPoint(x,y));
        for(int i=1;i<fields.length;i++){String[] xy=fields[i].split(":");if(xy.length!=2)throw new IllegalArgumentException("滑条控制点无效");double px=Double.parseDouble(xy[0]),py=Double.parseDouble(xy[1]);if(!Double.isFinite(px+py)||Math.abs(px)>2048||Math.abs(py)>2048)throw new IllegalArgumentException("滑条控制点超限");control.add(new PathPoint(px,py));}
        var poly=new ArrayList<PathPoint>();
        switch(fields[0]){
            case "L" -> control.forEach(p->append(poly,p));
            case "C" -> catmull(control,poly);
            case "P" -> {if(control.size()!=3||!arc(control,poly))beziers(control,poly);}
            default -> beziers(control,poly);
        }
        if(poly.size()<2)throw new IllegalArgumentException("滑条路径长度为零");
        double[] cumulative=new double[poly.size()];for(int i=1;i<poly.size();i++)cumulative[i]=cumulative[i-1]+distance(poly.get(i-1),poly.get(i));
        double actual=cumulative[cumulative.length-1];int count=Math.clamp((int)Math.ceil(length/8)+1,2,128);var output=new ArrayList<PathPoint>();int segment=1;
        for(int i=0;i<count;i++){
            double d=length*i/(count-1);PathPoint point;
            if(d>actual){var a=poly.get(poly.size()-2);var b=poly.getLast();double edge=distance(a,b);point=lerp(a,b,1+(d-actual)/edge);}
            else {while(segment<poly.size()-1&&cumulative[segment]<d)segment++;double edge=cumulative[segment]-cumulative[segment-1];point=lerp(poly.get(segment-1),poly.get(segment),(d-cumulative[segment-1])/edge);}
            // Keep outlying editor control points playable; never put a target outside the arena.
            output.add(new PathPoint(round(Math.clamp((point.x()-256)/256*5.6,-7.5,7.5)),round(Math.clamp(3.2+(384-point.z())/384*4.8,2,8.5))));
        }
        return new SliderPath(List.copyOf(output),spans,spanDuration);
    }
    private static double round(double value){return Math.rint(value*1000)/1000;}
    private static void beziers(List<PathPoint> controls,List<PathPoint> out){
        int first=0;for(int i=1;i<controls.size();i++)if(i==controls.size()-1||controls.get(i).equals(controls.get(i+1))){bezier(controls.subList(first,i+1),out,0);first=i+1;}
    }
    private static void bezier(List<PathPoint> p,List<PathPoint> out,int depth){
        if(p.size()<2){p.forEach(v->append(out,v));return;}
        double polygon=0;for(int i=1;i<p.size();i++)polygon+=distance(p.get(i-1),p.get(i));
        if(depth>=12||polygon-distance(p.getFirst(),p.getLast())<.05){append(out,p.getFirst());append(out,p.getLast());return;}
        var work=new ArrayList<>(p);var left=new ArrayList<PathPoint>();var right=new ArrayList<PathPoint>();left.add(work.getFirst());right.add(work.getLast());
        for(int size=p.size()-1;size>0;size--){for(int i=0;i<size;i++)work.set(i,lerp(work.get(i),work.get(i+1),.5));left.add(work.getFirst());right.add(work.get(size-1));}
        Collections.reverse(right);bezier(left,out,depth+1);bezier(right,out,depth+1);
    }
    private static void catmull(List<PathPoint> p,List<PathPoint> out){
        for(int i=0;i<p.size()-1;i++){var a=p.get(Math.max(0,i-1));var b=p.get(i);var c=p.get(i+1);var d=p.get(Math.min(p.size()-1,i+2));
            for(int step=0;step<=50;step++){double t=step/50.0;append(out,new PathPoint(cat(a.x(),b.x(),c.x(),d.x(),t),cat(a.z(),b.z(),c.z(),d.z(),t)));}
        }
    }
    private static double cat(double a,double b,double c,double d,double t){return .5*(2*b+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t);}
    private static double positiveAngle(double a){return (a%(2*Math.PI)+2*Math.PI)%(2*Math.PI);}
    private static boolean arc(List<PathPoint> p,List<PathPoint> out){
        var a=p.get(0);var b=p.get(1);var c=p.get(2);double determinant=2*(a.x()*(b.z()-c.z())+b.x()*(c.z()-a.z())+c.x()*(a.z()-b.z()));if(Math.abs(determinant)<1e-6)return false;
        double aa=a.x()*a.x()+a.z()*a.z(),bb=b.x()*b.x()+b.z()*b.z(),cc=c.x()*c.x()+c.z()*c.z();
        double cx=(aa*(b.z()-c.z())+bb*(c.z()-a.z())+cc*(a.z()-b.z()))/determinant,cy=(aa*(c.x()-b.x())+bb*(a.x()-c.x())+cc*(b.x()-a.x()))/determinant;
        double start=Math.atan2(a.z()-cy,a.x()-cx),mid=positiveAngle(Math.atan2(b.z()-cy,b.x()-cx)-start),end=positiveAngle(Math.atan2(c.z()-cy,c.x()-cx)-start),sweep=mid<=end?end:end-2*Math.PI,radius=Math.hypot(a.x()-cx,a.z()-cy);
        int count=Math.clamp((int)Math.ceil(Math.abs(sweep)*radius/3),8,2048);for(int i=0;i<=count;i++){double angle=start+sweep*i/count;append(out,new PathPoint(cx+radius*Math.cos(angle),cy+radius*Math.sin(angle)));}return true;
    }
}
