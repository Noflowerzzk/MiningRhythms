package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.*;
import cn.noflowerzzk.miningrhythms.audio.AudioClock;
import cn.noflowerzzk.miningrhythms.audio.HitSounds;
import cn.noflowerzzk.miningrhythms.core.ClientOsu;
import cn.noflowerzzk.miningrhythms.core.Model.Beatmap;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import java.nio.file.Path;
import java.util.*;

public final class LibraryScreen extends BaseScreen {
    private record Entry(String id,String title,String detail,String hash,Beatmap local){}
    private List<Entry> entries=List.of(),filtered=List.of();
    private boolean online=false,busy=false,loaded=false;
    private int page=0,selection=-1;
    private TextFieldWidget search;
    public LibraryScreen(Screen parent){super("MiningRhythms",parent);}
    @Override protected void init(){
        String query=search==null?"":search.getText();
        search=new TextFieldWidget(textRenderer,12,43,Math.max(80,width-158),20,Text.literal("搜索谱面"));search.setPlaceholder(Text.literal("搜索谱面"));search.setText(query);search.setChangedListener(s->filter());addDrawableChild(search);
        button(online?"在线谱面":"本地谱面",width-138,43,80,()->{online=!online;page=0;refresh();clearAndInit();});button("刷新",width-54,43,42,this::refresh);
        int w=Math.max(60,(width-40)/3);
        button("排名游玩",12,height-69,w,()->play(true));button("离线练习",20+w,height-69,w,()->play(false));button("导入谱面",28+2*w,height-69,w,()->client.setScreen(new ImportScreen(this)));
        button("返回",12,height-23,48,this::close);button("校准",64,height-23,48,()->client.setScreen(new CalibrationScreen(this)));button("设置",116,height-23,48,()->client.setScreen(new SettingsScreen(this)));button("记录",168,height-23,48,()->client.setScreen(new RecordsScreen(this)));
        button("<",width-72,height-23,26,()->{page=Math.max(0,page-1);selection=-1;});button(">",width-40,height-23,26,()->{page=Math.min(Math.max(0,(filtered.size()-1)/pageSize()),page+1);selection=-1;});
        if(!loaded){loaded=true;refresh();}else filter();
    }
    private int pageSize(){return Math.max(1,(height-156)/34);}
    private void filter(){String q=search==null?"":search.getText().toLowerCase(Locale.ROOT);filtered=entries.stream().filter(e->(e.title()+e.detail()).toLowerCase(Locale.ROOT).contains(q)).toList();selection=-1;page=0;}
    private Entry selected(){int i=page*pageSize()+selection;return selection<0||i>=filtered.size()?null:filtered.get(i);}
    public void refresh(){
        if(busy)return;busy=true;message="加载中…";boolean remote=online;
        MiningRhythms.task(()->{
            var out=new ArrayList<Entry>();
            if(remote)for(JsonObject m:MiningRhythms.api.catalog())out.add(new Entry(m.get("id").getAsString(),m.get("title").getAsString(),m.get("difficulty").getAsString()+" · "+m.get("bpm").getAsString()+" BPM",m.get("hash").getAsString(),null));
            else for(Beatmap m:MiningRhythms.library.list())out.add(new Entry(m.id(),m.manifest().title(),m.manifest().difficulty()+" · "+m.chart().notes().size()+" 音符"+(m.local()!=null?" · 本地转换":""),m.hash(),m));
            return out;
        },list->{busy=false;entries=list;filter();message=entries.isEmpty()?"拖入 .osz / .mrmap，或粘贴 osu! 链接":"选曲后开始游玩";smoke();},error->{busy=false;message=error;});
    }
    public void importFiles(List<Path> paths){
        if(busy)return;busy=true;message="正在导入…";
        MiningRhythms.task(()->{int count=0;for(Path path:paths){String name=path.toString().toLowerCase(Locale.ROOT);if(name.endsWith(".osz")){if(java.nio.file.Files.size(path)>128*1024*1024)throw new java.io.IOException("osz 大小超限");MiningRhythms.library.install(ClientOsu.convert(java.nio.file.Files.readAllBytes(path),null),null);}else if(name.endsWith(".mrmap")||name.endsWith(".mrlocal"))MiningRhythms.library.importFile(path);else continue;count++;}return count;},count->{busy=false;online=false;refresh();clearAndInit();},error->{busy=false;message=error;});
    }
    @Override public void onFilesDropped(List<Path> paths){importFiles(paths);}
    private void play(boolean ranked){
        if(client.world!=null&&!cn.noflowerzzk.miningrhythms.world.WorldPlay.ownsWorld()){message="请先保存并退出当前世界，从标题界面开始游玩";return;}
        Entry entry=selected();if(busy||entry==null){message="请先选择谱面";return;}busy=true;message=ranked?"验证身份与谱面…":"准备练习…";
        Api gameApi=MiningRhythms.api;
        record Prepared(Beatmap map,AudioClock audio,HitSounds sounds,String session){}
        MiningRhythms.task(()->{Beatmap map=entry.local()==null?MiningRhythms.library.install(gameApi.download(entry.id()),entry.hash()):entry.local();if(ranked&&map.local()!=null)throw new java.io.IOException("客户端转换谱请使用离线练习");String session=ranked?gameApi.session(map):null;AudioClock clock=map.local()==null?AudioClock.decode(map.audio(),MiningRhythms.config.volume):AudioClock.music(AudioClock.decodePcm(map.audio()),map.local().paddingMs(),map.chart().duration(),MiningRhythms.config.volume);try{return new Prepared(map,clock,new HitSounds(map,MiningRhythms.config.hitsoundVolume),session);}catch(Exception e){clock.close();throw e;}},p->{busy=false;try { cn.noflowerzzk.miningrhythms.world.WorldPlay.launch(this,p.map(),p.audio(),p.sounds(),gameApi,p.session(),MiningRhythms.SMOKE); } catch(Exception e) {p.sounds().close(); message=e.getMessage(); }},error->{busy=false;message=error;});
    }
    private boolean smokeLoaded;
    public void showImported(){online=false;if(search!=null)search.setText("");refresh();}
    private boolean smokeImportStarted;
    private int returnTicks,lastReturn;
    @Override public void tick(){
        if(!MiningRhythms.SMOKE||!Boolean.getBoolean("miningrhythms.smokeReturn")||ResultScreen.smokeReturns<=lastReturn)return;
        if(++returnTicks<25||busy)return;lastReturn=ResultScreen.smokeReturns;returnTicks=0;
        if(lastReturn>=2){MiningRhythms.LOG.info("RETURN TEST PASSED: two play-return cycles; library responsive");client.scheduleStop();}
        else{MiningRhythms.LOG.info("RETURN TEST: starting second play");selection=0;play(false);}
    }
    private void smoke(){if(!MiningRhythms.SMOKE||smokeLoaded)return;if(!smokeImportStarted&&!System.getProperty("miningrhythms.smokeImport","").isEmpty()){smokeImportStarted=true;client.setScreen(new ImportScreen(this));return;}if(entries.isEmpty()&&!online){online=true;refresh();clearAndInit();return;}if(!entries.isEmpty()){smokeLoaded=true;selection=0;String wanted=System.getProperty("miningrhythms.smokeMap","");if(!wanted.isEmpty())for(int i=0;i<filtered.size();i++)if(filtered.get(i).id().contains(wanted)){page=i/pageSize();selection=i%pageSize();break;}play(false);}}
    @Override public boolean mouseClicked(Click click,boolean doubled){
        if(click.button()==0&&click.y()>=73&&click.y()<height-83){int row=(int)((click.y()-73)/34);if(row<pageSize()&&page*pageSize()+row<filtered.size()){selection=row;return true;}}
        return super.mouseClicked(click,doubled);
    }
    @Override public void render(DrawContext ctx,int mx,int my,float dt){
        background(ctx);label(ctx,fit(MiningRhythms.status,width/2-12),width/2,13,MUTED);
        for(int i=0;i<pageSize();i++){int j=page*pageSize()+i;if(j>=filtered.size())break;Entry e=filtered.get(j);int y=73+i*34;ctx.fill(12,y,width-12,y+30,i==selection?0xff33472a:0xff1b251b);label(ctx,fit(e.title(),width-40),20,y+5,i==selection?GREEN:WHITE);label(ctx,fit(e.detail(),width-40),20,y+18,MUTED);}
        label(ctx,fit(message,width-24),12,height-42,MUTED);super.render(ctx,mx,my,dt);
    }
}
