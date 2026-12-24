package cn.noflowerzzk.miningrhythms.world;

import cn.noflowerzzk.miningrhythms.MiningRhythms;
import cn.noflowerzzk.miningrhythms.mixin.EntityFlagAccess;
import cn.noflowerzzk.miningrhythms.core.Judge;
import cn.noflowerzzk.miningrhythms.core.SliderGeometry;
import static cn.noflowerzzk.miningrhythms.core.Model.*;
import cn.noflowerzzk.miningrhythms.mixin.BlockDisplayAccess;
import cn.noflowerzzk.miningrhythms.mixin.DisplayAccess;
import cn.noflowerzzk.miningrhythms.mixin.TextDisplayAccess;
import net.minecraft.text.Text;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity;
import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.*;
import net.minecraft.entity.decoration.Brightness;
import net.minecraft.entity.decoration.DisplayEntity.BlockDisplayEntity;
import net.minecraft.particle.*;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.*;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Vanilla world entities, not a Screen renderer. All transforms use the audio clock. */
public final class StageScene implements AutoCloseable {
    private static final double GUIDE_Y=65.45;
    private static final AtomicInteger IDS=new AtomicInteger(-1_000_000);
    private final ClientWorld world;
    private final Chart chart;
    private final cn.noflowerzzk.miningrhythms.audio.HitSounds sounds;
    private final Map<String,Visual> visuals=new LinkedHashMap<>();
    private final Set<String> completed=new HashSet<>();
    private final List<Orb> orbs=new ArrayList<>();
    private final List<HitBurst> bursts=new ArrayList<>();
    private int headPulses,hitBursts;
    private int lastParticle=-1000;
    private final long initialOutlineDraws=StageRender.outlineDraws();
    private record Orb(ExperienceOrbEntity entity,Vec3d start,int time){}
    private record HitBurst(BlockDisplayEntity ore,Vec3d base,int time){}
    private final class Visual {
        final Note note;
        final BlockDisplayEntity ore;
        final List<BlockDisplayEntity> head=new ArrayList<>(),tail=new ArrayList<>(),track=new ArrayList<>(),arrows=new ArrayList<>(),returns=new ArrayList<>();
        TextDisplayEntity returnIcon,directionLabel;String returnSymbol="",directionText="";
        BlockDisplayEntity lead;
        boolean headEffect;int headHitAt=-10000;
        Visual(Note n,Note previous){
            note=n;ore=display(ore(n));
            Vec3d p=base(n);transform(ore,p.x,p.y,p.z,1,1,1);
            for(int i=0;i<12;i++)head.add(display(color(n)));
            if(n.slider()){
                int count=Math.min(48,n.path().points().size()-1);
                for(int i=0;i<count;i++){
                    PathPoint a=pathPoint(n,i/(double)count),b=pathPoint(n,(i+1)/(double)count);
                    var border=display(Blocks.GREEN_CONCRETE.getDefaultState());beam(border,a,b,.28,.22,GUIDE_Y-.11);track.add(border);
                    var core=display(Blocks.LIME_CONCRETE.getDefaultState());beam(core,a,b,.20,.20,GUIDE_Y-.075);track.add(core);
                }
                for(int i=0;i<9;i++)arrows.add(display(Blocks.WHITE_CONCRETE.getDefaultState()));
                directionLabel=textLabel(1.9f);
                if(SliderGeometry.nextTurn(n,n.time())!=null){
                    for(int i=0;i<10;i++)returns.add(display(Blocks.YELLOW_CONCRETE.getDefaultState()));
                    returnIcon=textLabel(2.0f);
                }
            }
            if(previous!=null){
                lead=display(Blocks.WHITE_CONCRETE.getDefaultState());
                Vec3d a=at(previous,previous.tail()).add(.5,.45,.5),b=p.add(.5,.45,.5),d=b.subtract(a);
                if(d.length()>.01){
                    lead.setPosition(a.x,GUIDE_Y,a.z);
                    Quaternionf rotation=new Quaternionf().rotationY((float)java.lang.Math.atan2(d.x,d.z));
                    ((DisplayAccess)lead).miningrhythms$transform(new AffineTransformation(new Vector3f(-.025f,0,0),rotation,new Vector3f(.05f,.008f,(float)d.length()),new Quaternionf()));
                    lead.tick();
                }
            }
        }
        void remove(){removeEntity(ore);head.forEach(StageScene.this::removeEntity);tail.forEach(StageScene.this::removeEntity);track.forEach(StageScene.this::removeEntity);arrows.forEach(StageScene.this::removeEntity);returns.forEach(StageScene.this::removeEntity);if(returnIcon!=null)removeEntity(returnIcon);if(directionLabel!=null)removeEntity(directionLabel);if(lead!=null)removeEntity(lead);}
    }
    public StageScene(ClientWorld world,Chart chart,cn.noflowerzzk.miningrhythms.audio.HitSounds sounds){this.world=world;this.chart=chart;this.sounds=sounds;}
    public Vec3d base(Note n){return chart.schemaVersion()>=2?new Vec3d(n.x(),65,n.z()):new Vec3d(n.x(),64,n.z()+n.y());}
    private Vec3d at(Note n,int time){var p=SliderGeometry.position(n,time);return n.slider()?new Vec3d(p.x(),65,p.z()):base(n);}
    private PathPoint pathPoint(Note n,double progress){var points=n.path().points();double v=progress*(points.size()-1);int i=Math.min(points.size()-2,(int)v);var a=points.get(i);var b=points.get(i+1);return new PathPoint(a.x()+(b.x()-a.x())*(v-i),a.z()+(b.z()-a.z())*(v-i));}
    private void beam(BlockDisplayEntity entity,PathPoint a,PathPoint b,double width,double height,double y){
        double x=b.x()-a.x(),z=b.z()-a.z(),length=Math.hypot(x,z);entity.setPosition(a.x()+.5,y,a.z()+.5);
        ((DisplayAccess)entity).miningrhythms$transform(new AffineTransformation(new Vector3f((float)(-width/2),0,0),new Quaternionf().rotationY((float)Math.atan2(x,z)),new Vector3f((float)width,(float)height,(float)Math.max(.001,length)),new Quaternionf()));entity.tick();
    }
    private void arrow(List<BlockDisplayEntity> entities,int offset,PathPoint center,double ux,double uz,double y){
        var tip=new PathPoint(center.x()+ux*.28,center.z()+uz*.28);
        beam(entities.get(offset),new PathPoint(center.x()-ux*.32,center.z()-uz*.32),tip,.11,.10,y);
        beam(entities.get(offset+1),new PathPoint(center.x()-ux*.05-uz*.28,center.z()-uz*.05+ux*.28),tip,.12,.10,y);
        beam(entities.get(offset+2),new PathPoint(center.x()-ux*.05+uz*.28,center.z()-uz*.05-ux*.28),tip,.12,.10,y);
    }
    private TextDisplayEntity textLabel(float scale){
        var entity=new TextDisplayEntity(EntityType.TEXT_DISPLAY,world);entity.setId(IDS.decrementAndGet());
        var display=(DisplayAccess)entity;display.miningrhythms$billboard(DisplayEntity.BillboardMode.CENTER);display.miningrhythms$brightness(Brightness.FULL);display.miningrhythms$width(4);display.miningrhythms$height(3);
        display.miningrhythms$transform(new AffineTransformation(new Vector3f(),new Quaternionf(),new Vector3f(scale),new Quaternionf()));
        ((TextDisplayAccess)entity).miningrhythms$background(0);world.addEntity(entity);return entity;
    }
    private void directionCue(Visual visual,Note note,double progress,int direction,int rank){
        double p=Math.clamp(progress+direction*.30,0,1),q=Math.clamp(p+direction*.025,0,1);var a=pathPoint(note,p);var b=pathPoint(note,q);
        double dx=b.x()-a.x(),dz=b.z()-a.z();boolean show=rank==0&&Math.hypot(dx,dz)>.001;String text="";
        if(show){
            var camera=MinecraftClient.getInstance().gameRenderer.getCamera();var projected=new Quaternionf(camera.getRotation()).conjugate().transform(new Vector3f((float)dx,0,(float)dz));
            int sector=Math.floorMod((int)Math.round(Math.atan2(projected.y,projected.x)/(Math.PI/4)),8);
            text=new String[]{"→","↗","↑","↖","←","↙","↓","↘"}[sector];
            visual.directionLabel.setPosition(a.x()+.5,66.42,a.z()+.5);
        }
        if(!text.equals(visual.directionText)){visual.directionText=text;((TextDisplayAccess)visual.directionLabel).miningrhythms$text(Text.literal(text).withColor(0xffffff));}
        visual.directionLabel.tick();
    }
    private void returnCue(Visual visual,Note note,int time,int rank){
        if(visual.returnIcon==null)return;
        var cue=SliderGeometry.nextTurn(note,time);boolean show=cue!=null&&rank==0;
        styles(visual.returns,show?.94f:0,rank,1);
        String text=show?"↶":"";
        if(!text.equals(visual.returnSymbol)){visual.returnSymbol=text;var access=(TextDisplayAccess)visual.returnIcon;access.miningrhythms$text(Text.literal(text).withColor(0xffde70));access.miningrhythms$background(0);}
        if(!show){visual.returnIcon.tick();return;}
        var end=pathPoint(note,cue.progress());var inside=pathPoint(note,cue.progress()==1?.96:.04);
        double dx=inside.x()-end.x(),dz=inside.z()-end.z(),length=Math.max(.0001,Math.hypot(dx,dz)),ux=dx/length,uz=dz/length;
        for(int i=0;i<2;i++)arrow(visual.returns,i*3,new PathPoint(end.x()+ux*(i*.38-.18),end.z()+uz*(i*.38-.18)),ux,uz,GUIDE_Y+.27);
        double r=.68;var corners=List.of(new PathPoint(end.x()-r,end.z()-r),new PathPoint(end.x()+r,end.z()-r),new PathPoint(end.x()+r,end.z()+r),new PathPoint(end.x()-r,end.z()+r));
        for(int i=0;i<4;i++)beam(visual.returns.get(6+i),corners.get(i),corners.get((i+1)%4),.09,.09,GUIDE_Y+.08);
        visual.returnIcon.setPosition(end.x()+.5,66.35,end.z()+.5);visual.returnIcon.tick();
    }
    private void style(BlockDisplayEntity entity,float alpha,int rank,float brightness){StageRender.style(entity.getId(),new StageRender.Style(alpha,rank,brightness));}
    private void styles(List<BlockDisplayEntity> entities,float alpha,int rank,float brightness){for(var entity:entities)style(entity,alpha,rank,brightness);}
    private boolean aimed(Note note,int time){
        var player=MinecraftClient.getInstance().player;if(player==null)return false;if(chart.schemaVersion()<2)return true;
        var direction=player.getRotationVec(1);var origin=player.getEyePos().subtract(.5,65,.5);
        return Judge.aim(chart,note,new Frame(time,direction.x,direction.y,true,direction.z,origin.x,origin.y,origin.z));
    }
    private BlockState ore(Note n){return(n.hold()?Blocks.EMERALD_ORE:Blocks.GOLD_ORE).getDefaultState();}
    private BlockState color(Note n){return(n.hold()?Blocks.LIME_CONCRETE:Blocks.YELLOW_CONCRETE).getDefaultState();}
    private BlockDisplayEntity display(BlockState block){
        var entity=new BlockDisplayEntity(EntityType.BLOCK_DISPLAY,world);entity.setId(IDS.decrementAndGet());
        ((BlockDisplayAccess)entity).miningrhythms$block(block);
        var access=(DisplayAccess)entity;access.miningrhythms$brightness(Brightness.FULL);access.miningrhythms$width(10);access.miningrhythms$height(10);
        world.addEntity(entity);return entity;
    }
    private void transform(BlockDisplayEntity entity,double x,double y,double z,double sx,double sy,double sz){
        entity.setPosition(x,y,z);
        ((DisplayAccess)entity).miningrhythms$transform(new AffineTransformation(new Vector3f(),new Quaternionf(),new Vector3f((float)sx,(float)sy,(float)sz),new Quaternionf()));
        // Refresh the vanilla display render state at render cadence rather than at 20 TPS.
        entity.tick();
    }
    private void cube(List<BlockDisplayEntity> edges,Vec3d base,double scale){cube(edges,base,scale,.022);}
    private void cube(List<BlockDisplayEntity> edges,Vec3d base,double scale,double width){
        if(edges.isEmpty())return;
        double h=scale/2,x=base.x+.5-h,y=base.y+.5-h,z=base.z+.5-h,w=width;
        int i=0;
        for(int a=0;a<2;a++)for(int b=0;b<2;b++)transform(edges.get(i++),x,y+a*scale,z+b*scale,scale+w,w,w);
        for(int a=0;a<2;a++)for(int b=0;b<2;b++)transform(edges.get(i++),x+a*scale,y,z+b*scale,w,scale+w,w);
        for(int a=0;a<2;a++)for(int b=0;b<2;b++)transform(edges.get(i++),x+a*scale,y+b*scale,z,w,w,scale+w);
    }
    public static double approachScale(int time,int hit,int approach){return 1+2*java.lang.Math.clamp((hit-time)/(double)approach,0,1);}
    public void update(int time,Judge.Evaluation evaluation,boolean held){
        Note previous=null;int rank=0;
        for(Note n:chart.notes()){
            boolean done=n.hold()?evaluation.tails().contains(n.id()):evaluation.heads().contains(n.id());
            if(done&&!completed.contains(n.id())){
                var visual=visuals.remove(n.id());if(visual!=null){String grade=(n.hold()?evaluation.tailGrades():evaluation.headGrades()).get(n.id());boolean success=!"miss".equals(grade);effect(n,time,success,n.hold()?3:1);if(success)burst(n,time);visual.remove();}
                completed.add(n.id());
            }
            if(!completed.contains(n.id())&&time>=n.time()-n.approach()&&rank<4){
                var v=visuals.get(n.id());if(v==null){v=new Visual(n,previous);visuals.put(n.id(),v);}
                if(!v.headEffect&&evaluation.heads().contains(n.id())){
                    v.headEffect=true;v.head.forEach(this::removeEntity);v.head.clear();
                    if(n.hold()&&!"miss".equals(evaluation.headGrades().get(n.id()))){v.headHitAt=time;headPulses++;effect(n,time,true,0);}
                }
                Vec3d target=at(n,time);scaledOre(v.ore,target,pressScale(time-v.headHitAt));
                float alpha=rank==0?1:rank==1?.46f:rank==2?.24f:.12f;
                style(v.ore,alpha,rank,rank==0?1:.75f);
                styles(v.head,rank==0?.92f:alpha*.55f,rank,1);styles(v.tail,rank==0?.82f:alpha*.5f,rank,1);
                if(v.lead!=null)style(v.lead,rank==1?.5f:0,rank,.9f);
                cube(v.head,base(n),approachScale(time,n.time(),n.approach()));
                boolean glowing=rank==0&&MiningRhythms.config.noteGlow;
                v.ore.setGlowing(glowing);((EntityFlagAccess)v.ore).miningrhythms$flag(6,glowing);
                if(n.slider()){
                    double progress=SliderGeometry.progress(n,time);int direction=((Math.min(n.path().spans()-1,(int)(Math.max(0,Math.min(time,n.tail())-n.time())/n.path().spanDuration())))&1)==0?1:-1;
                    for(int i=0;i<v.track.size();i++){double center=(i/2+.5)/(v.track.size()/2);boolean passed=v.headEffect&&(direction>0?center<progress:center>progress);style(v.track.get(i),alpha*(passed?.22f:i%2==0?.70f:.97f),rank,1);}
                    for(int i=0;i<3;i++){
                        double p=Math.clamp(progress+direction*(.16+i*.24),0,1),q=Math.clamp(p+direction*.025,0,1);var a=pathPoint(n,p);var b=pathPoint(n,q);double dx=b.x()-a.x(),dz=b.z()-a.z(),length=Math.hypot(dx,dz);
                        boolean show=rank==0&&length>.001;
                        if(show)arrow(v.arrows,i*3,a,dx/length,dz/length,GUIDE_Y+.16);
                        for(int j=0;j<3;j++)style(v.arrows.get(i*3+j),show?.98f:0,rank,1);
                    }
                    directionCue(v,n,progress,direction,rank);returnCue(v,n,time,rank);
                }
                if(n.hold()&&!n.slider()&&time>=n.tail()-n.approach()){
                    if(v.tail.isEmpty())for(int i=0;i<12;i++)v.tail.add(display(Blocks.LIME_CONCRETE.getDefaultState()));
                    cube(v.tail,base(n),approachScale(time,n.tail(),n.approach()));styles(v.tail,rank==0?.82f:alpha*.5f,rank,1);
                }
                if(held&&n.hold()&&v.headEffect&&!"miss".equals(evaluation.headGrades().get(n.id()))&&aimed(n,time)&&time-lastParticle>75){
                    Vec3d p=at(n,time).add(.5,.9,.5);world.addParticleClient(new BlockStateParticleEffect(ParticleTypes.BLOCK,ore(n)),p.x,p.y,p.z,.02,.04,.02);lastParticle=time;
                }
                rank++;
            }else if(!done){var hidden=visuals.remove(n.id());if(hidden!=null)hidden.remove();}
            previous=n;
        }
        var burstIterator=bursts.iterator();
        while(burstIterator.hasNext()){
            var burst=burstIterator.next();int age=time-burst.time();
            if(age>=140){removeEntity(burst.ore());burstIterator.remove();continue;}
            scaledOre(burst.ore(),burst.base(),pressScale(age));float fade=(float)Math.pow(1-age/140.0,2);
            style(burst.ore(),fade*.75f,age<80?-1:1,1);
        }
        var iterator=orbs.iterator();
        while(iterator.hasNext()){
            Orb orb=iterator.next();double t=java.lang.Math.clamp((time-orb.time)/650.0,0,1);
            var player=MinecraftClient.getInstance().player;Vec3d end=player==null?new Vec3d(.5,66.1,.5):new Vec3d(player.getX(),player.getY()+1.1,player.getZ());Vec3d p=orb.start.lerp(end,t*t).add(0,java.lang.Math.sin(t*java.lang.Math.PI)*.4,0);orb.entity.setPosition(p);orb.entity.setVelocity(Vec3d.ZERO);
            if(t>=1){removeEntity(orb.entity);iterator.remove();}
        }
    }
    private static double pressScale(int elapsed){
        if(elapsed<0||elapsed>=190)return 1;
        if(elapsed<45)return 1-.16*Math.sin(Math.PI*.5*elapsed/45.0);
        if(elapsed<110){double t=(elapsed-45)/65.0;return .84+.22*(1-Math.pow(1-t,2));}
        return 1+.06*Math.pow(1-(elapsed-110)/80.0,2);
    }
    private void scaledOre(BlockDisplayEntity entity,Vec3d base,double scale){
        double inset=(1-scale)/2;transform(entity,base.x+inset,base.y+inset,base.z+inset,scale,scale,scale);
    }
    private void burst(Note note,int time){
        var ore=display(ore(note));bursts.add(new HitBurst(ore,at(note,time),time));hitBursts++;
    }
    public boolean hasHitPulse(int time){
        return visuals.values().stream().anyMatch(v->time-v.headHitAt>=25&&time-v.headHitAt<65);
    }
    private void effect(Note n,int time,boolean success,int amount){
        Vec3d p=at(n,time).add(.5,.6,.5);
        if(success){
            world.addParticleClient(ParticleTypes.NOTE,p.x,p.y+.9,p.z,.3,0,0);
            for(int i=0;i<2;i++){
                var spark=MinecraftClient.getInstance().particleManager.addParticle(ParticleTypes.END_ROD,p.x+(world.random.nextDouble()-.5)*.5,p.y+.5,p.z+(world.random.nextDouble()-.5)*.5,0,.025,0);
                if(spark!=null){spark.scale(.6f);spark.setMaxAge(8);}
            }
            for(int i=0;i<12;i++)world.addParticleClient(new BlockStateParticleEffect(ParticleTypes.BLOCK,ore(n)),p.x,p.y,p.z,(world.random.nextDouble()-.5)*.15,world.random.nextDouble()*.15,(world.random.nextDouble()-.5)*.15);
            for(int i=0;i<amount;i++){var orb=new ExperienceOrbEntity(world,p.x+(i-amount/2.0)*.15,p.y,p.z,1);orb.setId(IDS.decrementAndGet());orb.setNoGravity(true);world.addEntity(orb);orbs.add(new Orb(orb,new Vec3d(orb.getX(),orb.getY(),orb.getZ()),time));}
        }else{
            for(int i=0;i<7;i++)world.addParticleClient(ParticleTypes.SMOKE,p.x,p.y+.4,p.z,(world.random.nextDouble()-.5)*.04,.03,(world.random.nextDouble()-.5)*.04);
        }
        var player=MinecraftClient.getInstance().player;
        if(success)sounds.play(n.id(),n.hold()&&amount==3);
        else if(player!=null)player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),.35f,.7f);
    }
    private void removeEntity(Entity e){StageRender.remove(e.getId());world.removeEntity(e.getId(),Entity.RemovalReason.DISCARDED);}
    @Override public void close(){if(MiningRhythms.SMOKE)MiningRhythms.LOG.info("Visual verification: nativeGlow={}, nativeOutlineDraws={}, guideHeight={}, headPulses={}, hitBursts={}",MiningRhythms.config.noteGlow,StageRender.outlineDraws()-initialOutlineDraws,GUIDE_Y-65,headPulses,hitBursts);visuals.values().forEach(Visual::remove);visuals.clear();orbs.forEach(o->removeEntity(o.entity));orbs.clear();bursts.forEach(b->removeEntity(b.ore()));bursts.clear();}
}
