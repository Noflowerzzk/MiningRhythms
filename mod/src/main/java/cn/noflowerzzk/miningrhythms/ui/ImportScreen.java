package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.MiningRhythms;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import java.nio.file.Path;
import java.util.List;

public final class ImportScreen extends BaseScreen {
    private TextFieldWidget path;
    private boolean busy;
    private boolean smokeStarted;
    @Override public void tick(){if(MiningRhythms.SMOKE&&!smokeStarted&&!System.getProperty("miningrhythms.smokeImport","").isEmpty()){smokeStarted=true;path.setText(System.getProperty("miningrhythms.smokeImport"));importInput();}}
    public ImportScreen(LibraryScreen parent){super("导入谱面",parent);}
    @Override protected void init(){String previous=path==null?"":path.getText();path=new TextFieldWidget(textRenderer,20,65,width-40,20,Text.literal("谱面链接或路径"));path.setMaxLength(2048);path.setPlaceholder(Text.literal("osu! 链接 / .osz / .mrmap 路径"));path.setText(previous);addDrawableChild(path);button("导入",20,96,80,this::importInput);button("打开谱面目录",108,96,110,()->Util.getOperatingSystem().open(MiningRhythms.library.directory()));button("返回",20,height-30,70,this::close);}
    private void importInput(){
        if(busy)return;String value=path.getText().replace("\"","").strip();
        if(!value.startsWith("https://")){try{onFilesDropped(List.of(Path.of(value)));}catch(Exception e){message="路径无效";}return;}
        busy=true;message="客户端正在获取谱面和音乐…";
        MiningRhythms.task(()->{
            return cn.noflowerzzk.miningrhythms.core.ClientOsu.importLink(value,MiningRhythms.library,text->net.minecraft.client.MinecraftClient.getInstance().execute(()->message=text));
        },map->{busy=false;message="已导入 "+map.manifest().title()+" · "+map.manifest().difficulty()+"（含音乐）";MiningRhythms.LOG.info("Osu link imported with audio: {}",map.id());if(client.currentScreen==this){((LibraryScreen)parent).showImported();client.setScreen(parent);}},error->{busy=false;message=error;});
    }
    @Override public void onFilesDropped(List<Path> paths){((LibraryScreen)parent).importFiles(paths);client.setScreen(parent);}
    @Override public void render(DrawContext ctx,int mx,int my,float dt){background(ctx);label(ctx,"客户端导入：osu! 链接 / .osz / .mrlocal / .mrmap",20,46,MUTED);label(ctx,fit(message,width-40),20,130,MUTED);super.render(ctx,mx,my,dt);}
}
