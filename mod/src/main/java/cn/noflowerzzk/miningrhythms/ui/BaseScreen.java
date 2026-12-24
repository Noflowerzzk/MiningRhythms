package cn.noflowerzzk.miningrhythms.ui;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public abstract class BaseScreen extends Screen {
    protected static final int GREEN=0xffb4ef85,WHITE=0xffe5ecdf,MUTED=0xff94a58a;
    protected final Screen parent;
    protected String message="";
    protected BaseScreen(String title,Screen parent){super(Text.literal(title));this.parent=parent;}
    protected ButtonWidget button(String text,int x,int y,int w,Runnable action){return addDrawableChild(ButtonWidget.builder(Text.literal(text),b->action.run()).dimensions(x,y,w,20).build());}
    protected void label(DrawContext ctx,String text,int x,int y,int color){ctx.drawTextWithShadow(textRenderer,text,x,y,color);}
    protected String fit(String value,int width){return textRenderer.trimToWidth(value,Math.max(10,width));}
    protected void background(DrawContext ctx){ctx.fillGradient(0,0,width,height,0xff101910,0xff0d1210);ctx.fill(0,0,width,34,0xff1c2919);label(ctx,title.getString(),12,12,GREEN);}
    @Override public void renderBackground(DrawContext ctx,int mx,int my,float dt){}
    @Override public boolean shouldPause(){return true;}
    @Override public void close(){if(parent instanceof net.minecraft.client.gui.screen.TitleScreen && cn.noflowerzzk.miningrhythms.world.WorldPlay.ownsWorld())cn.noflowerzzk.miningrhythms.world.WorldPlay.stopAndCloseWorld();client.setScreen(parent);}
}
