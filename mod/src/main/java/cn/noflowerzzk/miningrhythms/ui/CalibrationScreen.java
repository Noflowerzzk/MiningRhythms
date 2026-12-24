package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.MiningRhythms;
import cn.noflowerzzk.miningrhythms.audio.AudioClock;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import java.util.*;

public final class CalibrationScreen extends BaseScreen {
    private AudioClock clock;private boolean preparing;private final List<Integer> taps=new ArrayList<>();private int lastBeat=-1;
    public CalibrationScreen(Screen parent){super("音频校准",parent);}
    @Override protected void init(){button("开始",20,height-30,65,this::start);button("应用",93,height-30,65,this::apply);button("返回",166,height-30,65,this::close);}
    private void start(){if(preparing)return;preparing=true;if(clock!=null)clock.close();clock=null;taps.clear();lastBeat=-1;message="准备音频…";MiningRhythms.task(()->AudioClock.metronome(MiningRhythms.config.volume),audio->{preparing=false;if(client.currentScreen!=this){audio.close();return;}clock=audio;clock.play();message="听到节拍时按空格";},error->{preparing=false;message=error;});}
    private int median(){var sorted=taps.stream().sorted().toList();return sorted.isEmpty()?0:sorted.get(sorted.size()/2);}
    private void apply(){if(taps.size()<8){message="请至少记录 8 拍";return;}MiningRhythms.config.offset=Math.clamp(median(),-500,500);try{MiningRhythms.config.save(MiningRhythms.root);close();}catch(Exception e){message="无法保存设置";}}
    @Override public boolean keyPressed(KeyInput input){if(input.key()==GLFW.GLFW_KEY_SPACE&&clock!=null){int t=(int)clock.millis(),beat=(int)Math.round(t/500.0);if(beat>=2&&beat!=lastBeat&&t<29500){lastBeat=beat;taps.add(t-beat*500);message="已记录 "+taps.size()+" 拍 · 偏移 "+median()+" ms";}return true;}return super.keyPressed(input);}
    @Override public void render(DrawContext ctx,int x,int y,float dt){background(ctx);label(ctx,"听节拍，按空格。至少 8 拍。",20,51,MUTED);int t=clock==null?0:(int)clock.millis();int pulse=clock==null?0:(int)(20*Math.max(0,1-(t%500)/150.0));int cx=width/2,cy=height/2;ctx.fill(cx-16-pulse,cy-16-pulse,cx+16+pulse,cy+16+pulse,0xff52743d);ctx.fill(cx-12,cy-12,cx+12,cy+12,GREEN);label(ctx,fit(message,width-40),20,height-50,MUTED);super.render(ctx,x,y,dt);}
    @Override public void removed(){if(clock!=null)clock.close();}
}
