package cn.noflowerzzk.miningrhythms.ui;

import cn.noflowerzzk.miningrhythms.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import java.util.*;

public final class RecordsScreen extends BaseScreen {
    private List<Outbox.PlayRecord> records=List.of();private int page;
    public RecordsScreen(Screen parent){super("本地记录",parent);}
    @Override protected void init(){button("返回",12,height-28,65,this::close);button("<",width-75,height-28,28,()->{page=Math.max(0,page-1);load();});button(">",width-40,height-28,28,()->{page=Math.min(Math.max(0,(records.size()-1)/size()),page+1);load();});load();}
    private int size(){return Math.max(1,(height-82)/29);}
    private void load(){MiningRhythms.task(()->MiningRhythms.outbox.list(),list->{records=list;rebuild();},e->message=e);}
    private void rebuild(){clearChildren();button("返回",12,height-28,65,this::close);button("<",width-75,height-28,28,()->{page=Math.max(0,page-1);rebuild();});button(">",width-40,height-28,28,()->{page=Math.min(Math.max(0,(records.size()-1)/size()),page+1);rebuild();});for(int i=0;i<size();i++){int j=page*size()+i;if(j>=records.size())break;var r=records.get(j);button(fit(r.title+"  "+r.result.score()+"  "+r.message,width-45),12,44+i*29,width-24,()->client.setScreen(new ResultScreen(this,r)));}}
    @Override public void render(DrawContext ctx,int x,int y,float dt){background(ctx);if(records.isEmpty())label(ctx,"暂无记录",20,55,MUTED);if(!message.isEmpty())label(ctx,fit(message,width-30),15,height-43,MUTED);super.render(ctx,x,y,dt);}
}
