package cn.noflowerzzk.miningrhythms.world;

import cn.noflowerzzk.miningrhythms.*;
import cn.noflowerzzk.miningrhythms.audio.AudioClock;
import cn.noflowerzzk.miningrhythms.audio.HitSounds;
import cn.noflowerzzk.miningrhythms.core.Judge;
import static cn.noflowerzzk.miningrhythms.core.Model.*;
import cn.noflowerzzk.miningrhythms.ui.ResultScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.block.Blocks;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.rule.GameRules;
import net.minecraft.world.GameMode;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Hand;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.util.ScreenshotRecorder;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Owns a vanilla integrated world. Only the dedicated, marker-verified save may be mutated. */
public final class WorldPlay {
    public static WorldPlay active;
    private static Path ownedSave;
    private static String screenshot;
    private final MinecraftClient client=MinecraftClient.getInstance();
    private final Screen parent;
    private final Beatmap map;private final AudioClock audio;private final Api api;private final String session;
    private final int offset;private final boolean assisted;
    private final List<Frame> frames=new ArrayList<>();
    private final Map<BlockPos,String> visible=new HashMap<>();
    private final Set<String> removed=new HashSet<>();
    private volatile Vec3d aim=new Vec3d(0,0,1);
    private record Pose(Vec3d direction,Vec3d origin){}
    private volatile Pose pose=new Pose(new Vec3d(0,0,1),new Vec3d(0,1.62,0));
    private StageScene scene;
    private final HitSounds sounds;
    private volatile boolean down,paused,everPaused,finished,unreliable,ready;
    private boolean building,started,shot,sliderShot,priorityShot,returnCueShot,hitShot;private int ticks;private volatile int broken;private ScheduledFuture<?> sampler;
    private Judge.Evaluation evaluation;
    private WorldPlay(Screen parent,Beatmap map,AudioClock audio,HitSounds sounds,Api api,String session,boolean assisted){
        this.sounds=sounds;
        this.parent=parent;this.map=map;this.audio=audio;this.api=api;this.session=session;this.offset=MiningRhythms.config.offset;this.assisted=assisted;
        frames.add(map.chart().schemaVersion()>=3?new Frame(0,0,0,false,1.0,0.0,1.62,0.0):map.chart().schemaVersion()==2?new Frame(0,0,0,false,1.0):new Frame(0,9,9,false));evaluation=Judge.evaluate(map.chart(),snapshot(0));
    }
    public static void stopAndCloseWorld(){
        var g=active; if(g!=null){g.dispose();g.finished=true;active=null;}
        var c=MinecraftClient.getInstance();
        if(ownsWorld()) c.disconnect(net.minecraft.text.Text.literal("返回选曲"));
    }
    public static boolean isPlaying(){return active!=null&&!active.finished&&active.started;}
    public static boolean controlsLocked(){return active!=null&&!active.finished&&ownsWorld()&&(active.map.chart().schemaVersion()<3||!active.started);}
    public static boolean smokeWalking(){return isPlaying()&&active.map.chart().schemaVersion()>=3&&active.assisted&&Boolean.getBoolean("miningrhythms.smokeWalk");}
    public static boolean ownsWorld(){var c=MinecraftClient.getInstance();return ownedSave!=null&&c.getServer()!=null&&c.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().equals(ownedSave);}
    public static void launch(Screen parent,Beatmap map,AudioClock audio,HitSounds sounds,Api api,String session,boolean assisted){
        var c=MinecraftClient.getInstance();
        if(c.world!=null&&!ownsWorld()){audio.close();throw new IllegalStateException("请先保存并退出当前世界，再从标题界面进入音律矿脉");}
        try {
            if(active!=null)active.dispose();
            active=new WorldPlay(parent,map,audio,sounds,api,session,assisted);
            if(ownsWorld()){c.setScreen(null);return;}
            // The ID is generated locally. No existing user world is ever adopted by name.
            Path idFile=c.runDirectory.toPath().resolve("miningrhythms/arena-id.txt");
            String id=Files.exists(idFile)?Files.readString(idFile).trim():"MiningRhythms-"+UUID.randomUUID();
            if(!id.matches("MiningRhythms-[0-9a-f-]{36}"))throw new IllegalStateException("练习世界标识损坏");
            Path save=c.getLevelStorage().getSavesDirectory().resolve(id).toAbsolutePath().normalize();
            Path marker=save.resolve("miningrhythms-owned.txt");
            boolean exists=c.getLevelStorage().levelExists(id);
            if(Files.exists(save)&&(!Files.exists(marker)||!Files.readString(marker).equals(id)))throw new IllegalStateException("世界归属校验失败，不会修改该存档");
            Files.createDirectories(save);Files.writeString(marker,id);Files.writeString(idFile,id);ownedSave=save;
            if(exists)c.createIntegratedServerLoader().start(id,()->{active.dispose();active=null;c.setScreen(parent);});
            else {
                var data=DataConfiguration.SAFE_MODE;var rules=new GameRules(data.enabledFeatures());
                rules.setValue(GameRules.DO_MOB_SPAWNING,false,null);rules.setValue(GameRules.ADVANCE_TIME,false,null);rules.setValue(GameRules.ADVANCE_WEATHER,false,null);
                c.createIntegratedServerLoader().createAndStart(id,new LevelInfo("音律矿脉 · 独立练习场",GameMode.ADVENTURE,false,Difficulty.PEACEFUL,true,rules,data),new GeneratorOptions(62173L,false,false),lookup->lookup.getOrThrow(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),parent);
            }
        } catch(Exception e){if(active!=null)active.dispose();active=null;throw new IllegalStateException(e.getMessage(),e);}
    }
    // Integer carriers supplement native display entities; fractional targets retain their exact visual/ray bounds.
    private BlockPos position(Note n){return map.chart().schemaVersion()>=2?new BlockPos((int)Math.rint(n.x()),65,(int)Math.rint(n.z())):new BlockPos((int)n.x(),64,(int)(n.z()+n.y()));}
    private void prepare(){
        if(building||!ownsWorld()||client.player==null)return;building=true;
        var server=client.getServer();var uuid=client.player.getUuid();
        server.execute(()->{
            try {
                var world=server.getOverworld();var player=server.getPlayerManager().getPlayer(uuid);if(player==null)return;
                for(int x=-18;x<=18;x++)for(int z=-18;z<=18;z++){
                    world.setBlockState(new BlockPos(x,63,z),Blocks.BEDROCK.getDefaultState());
                    var floor=Blocks.DEEPSLATE_TILES;
                    if(Math.abs(x)<=12&&Math.abs(z)<=12)floor=Math.abs(x)==12||Math.abs(z)==12?Blocks.STRIPPED_DARK_OAK_LOG:((x+z)&1)==0?Blocks.BROWN_TERRACOTTA:Blocks.BROWN_CONCRETE;
                    world.setBlockState(new BlockPos(x,64,z),floor.getDefaultState());
                    for(int y=65;y<=79;y++)world.setBlockState(new BlockPos(x,y,z),(y==79?Blocks.DEEPSLATE:Math.abs(x)==18||Math.abs(z)==18?Blocks.DEEPSLATE_BRICKS:Blocks.AIR).getDefaultState());
                }
                for(int x:new int[]{-12,0,12})for(int z:new int[]{-12,0,12})world.setBlockState(new BlockPos(x,78,z),Blocks.SEA_LANTERN.getDefaultState());
                world.setTimeOfDay(6000);player.changeGameMode(GameMode.ADVENTURE);player.getInventory().clear();player.getInventory().setStack(0,new ItemStack(Items.NETHERITE_PICKAXE));player.getInventory().setSelectedSlot(0);
                player.getAttributeInstance(EntityAttributes.BLOCK_INTERACTION_RANGE).setBaseValue(10);
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION,-1,0,false,false,false));
                player.setNoGravity(map.chart().schemaVersion()<3);player.teleport(world,.5,65,.5,Set.of(),0,32,false);
                ready=true;
            } catch(Exception e){MiningRhythms.LOG.error("Arena setup failed",e);client.execute(()->abort("练习场创建失败"));}
        });
    }
    public static void tick(){if(active!=null)active.update();}
    private void update(){
        if(finished)return;
        if(!started){
            if(building&&client.world==null){dispose();finished=true;return;}
            if(client.world==null||client.player==null)return;prepare();
            if(ready&&++ticks>30&&client.currentScreen==null&&client.player.squaredDistanceTo(.5,65,.5)<1){
                started=true;scene=new StageScene(client.world,map.chart(),sounds);client.player.setYaw(0);client.player.setPitch(20);client.player.setNoGravity(map.chart().schemaVersion()<3);client.getMusicTracker().stop();audio.play();
                sampler=MiningRhythms.CLOCK.scheduleAtFixedRate(()->{try{sample(false);}catch(Exception e){unreliable=true;}},0,25,TimeUnit.MILLISECONDS);
                MiningRhythms.LOG.info("Real Minecraft arena ready: {}",ownedSave);
            }return;
        }
        if(client.world==null||client.player==null||!ownsWorld()){finish(false);return;}
        boolean pause=client.currentScreen!=null||(!client.isWindowFocused()&&!assisted);
        if(pause&&!paused){sample(true);down=false;sample(true);audio.pause();paused=true;everPaused=true;}
        else if(!pause&&paused){paused=false;audio.play();}
        if(paused)return;
        if(map.chart().schemaVersion()<3){client.player.setPosition(.5,65,.5);client.player.setVelocity(Vec3d.ZERO);client.player.setNoGravity(true);}
        client.player.getInventory().setSelectedSlot(0);
        captureAim();int t=time();evaluation=Judge.evaluate(map.chart(),snapshot(t));scene.update(t,evaluation,down);updateBlocks(t);
        client.player.experienceLevel=evaluation.result().hp();client.player.experienceProgress=evaluation.result().hp()/100f;
        if(t>=map.chart().duration()||evaluation.result().hp()<=0||audio.ended())finish(true);
    }
    /** Runs after vanilla mouse look, keeping normal Minecraft camera, crosshair and hand rendering. */
    public static void frame(){
        var g=active;if(g==null||!g.started||g.finished||g.paused)return;
        if(g.assisted&&!Boolean.getBoolean("miningrhythms.smokeFailure"))g.autoInput();g.captureAim();g.sample(false);
        if(g.scene!=null)g.scene.update(g.time(),g.evaluation,g.down);
        if(g.assisted&&!g.hitShot&&g.scene!=null&&g.scene.hasHitPulse(g.time())){g.hitShot=true;screenshot="miningrhythms-hit.png";}
        if(g.assisted&&!g.sliderShot){Note slider=g.map.chart().notes().stream().filter(Note::slider).findFirst().orElse(null);if(slider!=null&&g.time()>slider.time()+(slider.tail()-slider.time())/3){g.sliderShot=true;screenshot="miningrhythms-slider.png";}}
        if(g.assisted&&!g.returnCueShot){Note repeated=g.map.chart().notes().stream().filter(n->n.slider()&&cn.noflowerzzk.miningrhythms.core.SliderGeometry.nextTurn(n,n.time())!=null).findFirst().orElse(null);if(repeated!=null){var cue=cn.noflowerzzk.miningrhythms.core.SliderGeometry.nextTurn(repeated,repeated.time());if(g.time()>cue.time()-Math.min(300,repeated.path().spanDuration()/4)){g.returnCueShot=true;screenshot="miningrhythms-return.png";}}}
        if(g.assisted&&!g.priorityShot){long visible=g.map.chart().notes().stream().filter(n->g.time()>=n.time()-n.approach()&&g.time()<n.time()&&!g.evaluation.heads().contains(n.id())).count();if(visible>=2){g.priorityShot=true;screenshot="miningrhythms-priority.png";}}
        if(g.assisted&&!g.shot&&g.time()>g.map.chart().notes().getFirst().time()-100){g.shot=true;screenshot="miningrhythms-world.png";}
    }
    private void captureAim(){
        if(client.player!=null){aim=client.player.getRotationVec(1);pose=new Pose(aim,client.player.getEyePos().subtract(.5,65,.5));}
    }
    public static void click(int action){var g=active;if(g==null||!isPlaying()||g.paused)return;g.captureAim();g.down=action!=GLFW.GLFW_RELEASE;g.sample(true);if(g.down)g.client.player.swingHand(Hand.MAIN_HAND);int t=g.time();g.evaluation=Judge.evaluate(g.map.chart(),g.snapshot(t));if(g.scene!=null)g.scene.update(t,g.evaluation,g.down);}
    private void autoInput(){
        int t=time();Note n=map.chart().notes().stream().filter(a->t>=a.time()-180&&t<=a.tail()+70).findFirst().orElse(null);
        boolean press=false;
        if(n!=null){Vec3d eye=map.chart().schemaVersion()>=3?client.player.getEyePos().subtract(.5,65,.5):new Vec3d(0,1.62,0);var target=cn.noflowerzzk.miningrhythms.core.SliderGeometry.position(n,t);double x=target.x()-eye.x,z=(map.chart().schemaVersion()>=2?target.z():n.z()+n.y())-eye.z;double drop=eye.y-(map.chart().schemaVersion()>=2?.5:0);client.player.setYaw((float)-Math.toDegrees(Math.atan2(x,z)));client.player.setPitch((float)Math.toDegrees(Math.atan2(drop,Math.hypot(x,z))));press=t>=n.time()&&(n.slider()?t<=n.tail():n.hold()?t<n.tail():t<n.time()+30);}
        captureAim();if(press!=down){down=press;sample(true);if(down)client.player.swingHand(Hand.MAIN_HAND);}
    }
    private void updateBlocks(int t){
        Map<BlockPos,Note> wanted=new LinkedHashMap<>();
        for(Note n:map.chart().notes()){
            boolean done=n.hold()?evaluation.tails().contains(n.id()):evaluation.heads().contains(n.id());
            if(done||t>n.tail()+141){if(removed.add(n.id())&&visible.containsValue(n.id()))breakNote(n);continue;}
            if(map.chart().schemaVersion()<3&&t>=n.time()-n.approach()&&(map.chart().schemaVersion()==1||(Math.abs(n.x()-Math.rint(n.x()))<1e-8&&Math.abs(n.z()-Math.rint(n.z()))<1e-8)))wanted.putIfAbsent(position(n),n);
        }
        for(var e:wanted.entrySet()){
            Note n=e.getValue();BlockPos pos=e.getKey();if(!n.id().equals(visible.get(pos))){visible.put(pos,n.id());var server=client.getServer();server.execute(()->server.getOverworld().setBlockState(pos,(n.hold()?Blocks.EMERALD_ORE:Blocks.GOLD_ORE).getDefaultState()));}
            int crack=n.hold()&&down&&evaluation.heads().contains(n.id())?(int)Math.clamp(9.0*(t-n.time())/(n.tail()-n.time()),0,9):(int)Math.clamp(9.0*(t-(n.time()-n.approach()))/n.approach(),0,9);
            client.world.setBlockBreakingInfo(71000+pos.hashCode(),pos,crack);
        }
        if(down&&ticks++%4==0)client.player.swingHand(Hand.MAIN_HAND);
    }
    private void breakNote(Note n){
        BlockPos pos=position(n);if(!n.id().equals(visible.remove(pos)))return;
        client.world.setBlockBreakingInfo(71000+pos.hashCode(),pos,-1);
        var server=client.getServer();server.execute(()->{if(server.getOverworld().breakBlock(pos,false))broken++;server.getOverworld().setBlockState(pos,(map.chart().schemaVersion()>=2?Blocks.AIR:Blocks.BROWN_TERRACOTTA).getDefaultState());});
    }
    private int time(){return Math.clamp((int)audio.millis()-1000-offset,0,map.chart().duration());}
    private synchronized void sample(boolean force){
        if(!started||paused||finished)return;int t=Math.max(time(),frames.getLast().t());Frame last=frames.getLast();
        if(t==0&&map.chart().schemaVersion()>=3){Pose p=pose;Vec3d v=p.direction(),o=p.origin();frames.set(0,new Frame(0,v.x,v.y,false,v.z,o.x,o.y,o.z));return;}
        if(frames.size()>=74998){unreliable=true;return;}if(!force&&t-last.t()<10)return;if(t-last.t()>100)unreliable=true;
        Pose p=pose;Vec3d v=p.direction(),o=p.origin();
        frames.add(map.chart().schemaVersion()>=3?new Frame(t,v.x,v.y,down,v.z,o.x,o.y,o.z):map.chart().schemaVersion()==2?new Frame(t,v.x,v.y,down,v.z):new Frame(t,v.z<=.05?9:Math.clamp(v.x/v.z,-9,9),v.z<=.05?9:Math.clamp(v.y/v.z,-9,9),down));
    }
    private synchronized Replay snapshot(int end){return new Replay(map.chart().schemaVersion(),RULESET,List.copyOf(frames),Math.max(frames.getLast().t(),end),everPaused,assisted,offset);}
    private void finish(boolean show){
        if(finished)return;sample(true);Replay replay=snapshot(time());finished=true;dispose();var result=Judge.evaluate(map.chart(),replay).result();
        MiningRhythms.LOG.info("World play finished: {} score, {} actual blocks broken, assisted={}",result.score(),broken,assisted);
        MiningRhythms.task(()->{var r=MiningRhythms.outbox.record(map,replay,result,api,unreliable||assisted?null:session);if(unreliable){r.message="采样中断，仅保留本地";MiningRhythms.outbox.save(r);}return r;},r->{if(show)client.setScreen(new ResultScreen(parent,r));MiningRhythms.IO.submit(()->{try{MiningRhythms.outbox.flush(api);}catch(Exception ignored){}});},e->abort(e));
    }
    private void dispose(){if(sampler!=null)sampler.cancel(false);audio.close();sounds.close();if(scene!=null){scene.close();scene=null;}}
    private void abort(String error){dispose();finished=true;MiningRhythms.status=error;client.setScreen(parent);}
    public static void hud(DrawContext ctx){
        var g=active;if(g==null||!g.started||g.finished)return;var c=g.client;var f=c.textRenderer;int w=ctx.getScaledWindowWidth();var r=g.evaluation.result();
        ctx.drawTextWithShadow(f,g.map.manifest().title(),8,8,0xffe5ecdf);
        int judged=r.counts().values().stream().mapToInt(Integer::intValue).sum();double liveAccuracy=judged==0?100:100.0*(r.counts().get("perfect")*10+r.counts().get("great")*8+r.counts().get("good")*5)/(10*judged);
        String score=String.format(Locale.ROOT,"%05d   %.2f%%",r.score(),liveAccuracy);ctx.drawTextWithShadow(f,score,w-f.getWidth(score)-8,21,0xffeeeeee);
        ctx.drawTextWithShadow(f,g.assisted?"自动演示":g.session==null?"练习":"排名",8,21,0xff94a58a);
        ctx.drawTextWithShadow(f,g.evaluation.combo()+"×",8,ctx.getScaledWindowHeight()-58,0xffeeeeee);
        ctx.fill(0,0,(int)(w*g.time()/(double)g.map.chart().duration()),2,0xffb4ef85);
        Note slider=g.map.chart().notes().stream().filter(n->n.slider()&&g.time()>=n.time()&&g.time()<n.tail()&&!g.evaluation.tails().contains(n.id())).findFirst().orElse(null);
        if(slider!=null){Pose pose=g.pose;Frame inputFrame=new Frame(g.time(),pose.direction().x,pose.direction().y,g.down,pose.direction().z,pose.origin().x,pose.origin().y,pose.origin().z);boolean tracking=g.down&&Judge.aim(g.map.chart(),slider,inputFrame);double progress=(g.time()-slider.time())/(double)(slider.tail()-slider.time());
            String hint=(tracking?"跟随":"按住并跟随")+"  "+(int)(progress*100)+"%";ctx.drawCenteredTextWithShadow(c.textRenderer,hint,w/2,ctx.getScaledWindowHeight()/2+18,tracking?0xffb4ef85:0xffffbe74);
        }
        if(g.time()-g.evaluation.lastTime()<400)ctx.drawCenteredTextWithShadow(f,g.evaluation.lastGrade().toUpperCase(Locale.ROOT),w/2,ctx.getScaledWindowHeight()-72,"miss".equals(g.evaluation.lastGrade())?0xffed7373:0xffb4ef85);
    }
    public static void requestScreenshot(String name){screenshot=name;}
    public static void afterRender(){if(screenshot!=null){String name=screenshot;screenshot=null;var c=MinecraftClient.getInstance();ScreenshotRecorder.saveScreenshot(c.runDirectory,name,c.getFramebuffer(),1,t->MiningRhythms.LOG.info("Screenshot {}",name));}}
}
