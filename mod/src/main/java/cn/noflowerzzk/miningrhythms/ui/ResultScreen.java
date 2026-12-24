package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.Util;
import java.net.URI;
import java.util.Locale;

public final class ResultScreen extends BaseScreen {
    public static int smokeReturns;
    private Outbox.PlayRecord record;private long nextPoll;private boolean polling,screenshot;private final long opened=System.currentTimeMillis();
    public ResultScreen(Screen parent,Outbox.PlayRecord record){super("游玩结果",parent);this.record=record;}
    @Override public void close(){
        long began=System.nanoTime();
        var target=parent;
        if(cn.noflowerzzk.miningrhythms.world.WorldPlay.ownsWorld()){
            cn.noflowerzzk.miningrhythms.world.WorldPlay.stopAndCloseWorld();
            client.setScreen(target);
        } else super.close();
        if(MiningRhythms.SMOKE&&Boolean.getBoolean("miningrhythms.smokeReturn")){
            if(client.world!=null||client.getServer()!=null)throw new IllegalStateException("World was not detached on return");
            smokeReturns++;
            MiningRhythms.LOG.info("RETURN TEST: returned {} in {} ms, world detached",smokeReturns,(System.nanoTime()-began)/1_000_000);
        }
    }
    @Override protected void init(){button("返回选曲",20,height-29,90,this::close);button("重试上传",118,height-29,85,()->{MiningRhythms.authenticate();nextPoll=0;MiningRhythms.IO.submit(()->{try{MiningRhythms.outbox.flush(MiningRhythms.api);}catch(Exception ignored){}});});button("网站成绩",211,height-29,85,()->{if(record.scoreId!=null)Util.getOperatingSystem().open(URI.create(record.server+"/scores/"+record.scoreId));else message="本局尚无在线成绩";});}
    @Override public void tick(){if(!polling&&System.currentTimeMillis()>nextPoll){nextPoll=System.currentTimeMillis()+2000;polling=true;MiningRhythms.task(()->MiningRhythms.outbox.read(record.id),r->{record=r;polling=false;},e->polling=false);}
        if(MiningRhythms.SMOKE&&Boolean.getBoolean("miningrhythms.smokeReturn")&&System.currentTimeMillis()-opened>2500){MiningRhythms.LOG.info("RETURN TEST: clicking return to library");close();return;}
        if(MiningRhythms.SMOKE&&System.currentTimeMillis()-opened>5000)client.scheduleStop();
    }
    @Override public void render(DrawContext ctx,int x,int y,float dt){background(ctx);var r=record.result;label(ctx,fit(record.title,width-40),20,47,WHITE);label(ctx,r.rank()+"   "+String.format(Locale.ROOT,"%,d",r.score())+" / 10,000",20,69,GREEN);label(ctx,String.format(Locale.ROOT,"%.2f%%   %dx   %s",r.accuracy(),r.maxCombo(),r.passed()?"通关":"未通关"),20,89,WHITE);int row=112;for(String g:new String[]{"perfect","great","good","miss"}){label(ctx,g.toUpperCase(Locale.ROOT)+"  "+r.counts().get(g),20,row,g.equals("miss")?0xffd99b93:MUTED);row+=13;}label(ctx,fit(message.isEmpty()?record.message:message,width-40),20,height-44,MUTED);super.render(ctx,x,y,dt);if(MiningRhythms.SMOKE&&!screenshot&&System.currentTimeMillis()-opened>1500){screenshot=true;cn.noflowerzzk.miningrhythms.world.WorldPlay.requestScreenshot("miningrhythms-result.png");}}
}
