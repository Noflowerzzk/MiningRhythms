package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public final class SettingsScreen extends BaseScreen {
    private TextFieldWidget server,offset,volume,hitsounds;
    private boolean noteGlow;
    private net.minecraft.client.gui.widget.ButtonWidget glowButton;
    public SettingsScreen(Screen parent){super("设置",parent);noteGlow=MiningRhythms.config.noteGlow;}
    private TextFieldWidget field(String value,int x,int y,int w){var f=new TextFieldWidget(textRenderer,x,y,w,20,Text.literal(value));f.setMaxLength(200);f.setText(value);return addDrawableChild(f);}
    @Override protected void init(){server=field(MiningRhythms.config.server,20,56,width-40);offset=field(""+MiningRhythms.config.offset,20,99,75);volume=field(""+MiningRhythms.config.volume,110,99,75);hitsounds=field(""+MiningRhythms.config.hitsoundVolume,200,99,75);glowButton=button("原版发光："+(noteGlow?"开":"关"),20,132,150,()->{noteGlow=!noteGlow;glowButton.setMessage(Text.literal("原版发光："+(noteGlow?"开":"关")));});button("保存",20,height-30,70,this::save);button("返回",98,height-30,70,this::close);}
    private void save(){try{Config c=new Config();c.server=Config.validateServer(server.getText());c.offset=Math.clamp(Integer.parseInt(offset.getText()),-500,500);c.volume=Math.clamp(Double.parseDouble(volume.getText()),0,1);c.hitsoundVolume=Math.clamp(Double.parseDouble(hitsounds.getText()),0,1);if(!Double.isFinite(c.volume)||!Double.isFinite(c.hitsoundVolume))throw new IllegalArgumentException();c.noteGlow=noteGlow;c.save(MiningRhythms.root);if(!c.server.equals(MiningRhythms.api.server))MiningRhythms.api=new Api(c.server);MiningRhythms.config=c;close();}catch(Exception e){message="检查地址或数值；远程地址须为 HTTPS";}}
    @Override public void render(DrawContext ctx,int mx,int my,float dt){background(ctx);label(ctx,"成绩服务器（离线游玩不需要）",20,42,MUTED);label(ctx,"偏移 ms",20,86,MUTED);label(ctx,"音乐 0–1",110,86,MUTED);label(ctx,"打击音 0–1",200,86,MUTED);label(ctx,fit(message,width-40),20,165,MUTED);super.render(ctx,mx,my,dt);}
}
