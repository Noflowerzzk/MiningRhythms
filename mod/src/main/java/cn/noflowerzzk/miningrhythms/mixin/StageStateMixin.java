package cn.noflowerzzk.miningrhythms.mixin;

import cn.noflowerzzk.miningrhythms.world.StageRender;
import net.minecraft.client.render.entity.state.BlockDisplayEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockDisplayEntityRenderState.class)
public class StageStateMixin implements StageRender.State {
    @Unique private StageRender.Style miningrhythms$style;
    public StageRender.Style miningrhythms$style(){return miningrhythms$style;}
    public void miningrhythms$style(StageRender.Style style){miningrhythms$style=style;}
}
