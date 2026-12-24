package cn.noflowerzzk.miningrhythms.core;

import java.util.*;
import static cn.noflowerzzk.miningrhythms.core.Model.*;

/** Pure deterministic mining-v1 rules. Input time has already been calibrated. */
public final class Judge {
    private Judge() {}
    public static String grade(int delta) {
        int d = Math.abs(delta);
        return d <= 35 ? "perfect" : d <= 80 ? "great" : d <= 140 ? "good" : "miss";
    }
    public static boolean target(Note n, double x, double y) {
        if(y>=-.01)return false;double depth=-1.62/y;
        return depth>0 && Math.abs(x*depth-n.x())<=.5 && Math.abs(depth-(n.z()+n.y()))<=.5;
    }
    private record Event(int time, String grade, String id, boolean tail) {}
    public record Evaluation(Result result, Set<String> heads, Set<String> tails, String lastGrade, int lastTime, int combo, Map<String,String> headGrades, Map<String,String> tailGrades) {}
    public static boolean stageTarget(Note n,double x,double y,double z){
        return stageTarget(n,x,y,z,0,1.62,0);
    }
    public static boolean stageTarget(Note n,double x,double y,double z,double ox,double oy,double oz){
        return stageTarget(n,x,y,z,ox,oy,oz,10);
    }
    private static boolean stageTarget(Note n,double x,double y,double z,double ox,double oy,double oz,double range){
        double near=0,far=range;
        for(double[] axis:new double[][]{{x,n.x()-.5-ox,n.x()+.5-ox},{y,-oy,1-oy},{z,n.z()-.5-oz,n.z()+.5-oz}}){
            double d=axis[0],min=axis[1],max=axis[2];
            if(Math.abs(d)<1e-9){if(min>0||max<0)return false;continue;}
            double a=min/d,b=max/d;near=Math.max(near,Math.min(a,b));far=Math.min(far,Math.max(a,b));if(near>far)return false;
        }return far>=near;
    }
    public static boolean aim(Chart c,Note n,Frame f){if(n.slider()){var p=SliderGeometry.position(n,f.t());n=new Note(n.id(),n.type(),n.time(),n.endTime(),p.x(),0,p.z(),n.approach(),n.path());}return c.schemaVersion()>=2?stageTarget(n,f.x(),f.y(),f.z(),c.schemaVersion()>=3?f.ox():0,c.schemaVersion()>=3?f.oy():1.62,c.schemaVersion()>=3?f.oz():0,c.schemaVersion()>=4?14:10):target(n,f.x(),f.y());}
    private static int lowerBound(List<Frame> frames, int t) {
        int low=0, high=frames.size();
        while(low<high){int mid=(low+high)>>>1;if(frames.get(mid).t()<t)low=mid+1;else high=mid;}
        return low;
    }
    public static Evaluation evaluate(Chart chart, Replay replay) {
        if(chart.schemaVersion()!=replay.schemaVersion())throw new IllegalArgumentException("Coordinate version mismatch");
        if(replay.schemaVersion()>=2)for(Frame f:replay.frames())if(f.z()==null||!Double.isFinite(f.x()+f.y()+f.z())||Math.abs(Math.sqrt(f.x()*f.x()+f.y()*f.y()+f.z()*f.z())-1)>.01)throw new IllegalArgumentException("Invalid look vector");
        if(replay.schemaVersion()>=3){Frame p=null;for(Frame f:replay.frames()){
            if(f.ox()==null||f.oy()==null||f.oz()==null||!Double.isFinite(f.ox()+f.oy()+f.oz())||Math.abs(f.ox())>20||Math.abs(f.oz())>20||f.oy()<0||f.oy()>5)throw new IllegalArgumentException("Invalid player position");
            if(p!=null&&Math.sqrt(Math.pow(f.ox()-p.ox(),2)+Math.pow(f.oy()-p.oy(),2)+Math.pow(f.oz()-p.oz(),2))>.8+12*(f.t()-p.t())/1000.0)throw new IllegalArgumentException("Invalid player movement");p=f;
        }}
        var frames=replay.frames();
        var presses=new ArrayList<Frame>();
        int previous=-1; boolean down=false;
        for(Frame f:frames){
            if(f.t()<previous || f.t()>replay.endTime()) throw new IllegalArgumentException("Invalid replay times");
            if(f.down()&&!down)presses.add(f);
            down=f.down();previous=f.t();
        }
        var used=Collections.newSetFromMap(new IdentityHashMap<Frame,Boolean>());
        var events=new ArrayList<Event>();
        for(Note n:chart.notes()){
            Frame hit=null;
            for(int i=lowerBound(presses,n.time()-140);i<presses.size()&&presses.get(i).t()<=n.time()+140;i++){
                Frame f=presses.get(i);if(!used.contains(f)&&aim(chart,n,f)){hit=f;break;}
            }
            if(hit!=null)used.add(hit);
            events.add(new Event(hit==null?n.time()+141:hit.t(),hit==null?"miss":grade(hit.t()-n.time()),n.id(),false));
            if(n.slider()){
                int good=0,total=0,index=lowerBound(frames,n.time());
                Frame state=index>0?frames.get(index-1):null;
                // Fixed 50 ms checkpoints use replay sample state, independent of render cadence.
                for(int t=n.time()+50;t<=n.tail();t+=50){
                    while(index<frames.size()&&frames.get(index).t()<=t)state=frames.get(index++);
                    total++;if(state!=null&&t-state.t()<=100&&state.down()){
                        Frame check=new Frame(t,state.x(),state.y(),true,state.z(),state.ox(),state.oy(),state.oz());if(aim(chart,n,check))good++;
                    }
                }
                double ratio=total==0?0:good/(double)total;
                String tail=hit==null?"miss":ratio>=.98?"perfect":ratio>=.9?"great":ratio>=.75?"good":"miss";
                events.add(new Event(n.tail(),tail,n.id(),true));
            }else if(n.hold()){
                int time=n.endTime()+141;String tail="miss";
                if(hit!=null){
                    for(int i=lowerBound(frames,hit.t()+1);i<frames.size();i++){
                        Frame f=frames.get(i);if(f.t()>n.endTime()+140)break;
                        if(!f.down()||!aim(chart,n,f)){time=f.t();tail=aim(chart,n,f)?grade(f.t()-n.endTime()):"miss";break;}
                    }
                }
                events.add(new Event(time,tail,n.id(),true));
            }
        }
        events.sort(Comparator.comparingInt(Event::time));
        var counts=new LinkedHashMap<String,Integer>();for(String g:List.of("perfect","great","good","miss"))counts.put(g,0);
        int points=0,combo=0,maxCombo=0,hp=100,lastTime=-10000;String lastGrade="";
        var heads=new HashSet<String>();var tails=new HashSet<String>();
        var headGrades=new HashMap<String,String>();var tailGrades=new HashMap<String,String>();
        for(Event e:events){
            if(e.time()>replay.endTime()||hp<=0)break;
            counts.merge(e.grade(),1,Integer::sum);
            int p=switch(e.grade()){case "perfect"->10;case "great"->8;case "good"->5;default->0;};
            points+=p;combo=p==0?0:combo+1;maxCombo=Math.max(maxCombo,combo);hp=Math.min(100,hp+(p==0?-10:p));
            (e.tail()?tails:heads).add(e.id());lastGrade=e.grade();lastTime=e.time();
            (e.tail()?tailGrades:headGrades).put(e.id(),e.grade());
        }
        int total=chart.notes().stream().mapToInt(n->n.hold()?2:1).sum();
        int score=(int)Math.floor(10000.0*points/(total*10));
        var result=new Result(score,100.0*points/(total*10),maxCombo,counts,Math.max(0,hp),hp>0&&replay.endTime()>=chart.duration(),score==10000?"X":score>=9000?"S":score>=8000?"A":score>=7000?"B":"C");
        return new Evaluation(result,heads,tails,lastGrade,lastTime,combo,headGrades,tailGrades);
    }
}
