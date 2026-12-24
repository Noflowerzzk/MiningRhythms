package cn.noflowerzzk.miningrhythms.mixin;

import cn.noflowerzzk.miningrhythms.world.StageRender;
import net.minecraft.client.render.entity.DisplayEntityRenderer;
import net.minecraft.client.render.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.DisplayEntity.BlockDisplayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayEntityRenderer.BlockDisplayEntityRenderer.class)
public class StageDisplayRendererMixin {
    @Inject(method="updateRenderState(Lnet/minecraft/entity/decoration/DisplayEntity$BlockDisplayEntity;Lnet/minecraft/client/render/entity/state/BlockDisplayEntityRenderState;F)V",at=@At("TAIL"))
    private void miningrhythms$style(BlockDisplayEntity entity,BlockDisplayEntityRenderState state,float delta,CallbackInfo ci){
        ((StageRender.State)state).miningrhythms$style(StageRender.style(entity.getId()));
    }
    @Inject(method="render(Lnet/minecraft/client/render/entity/state/BlockDisplayEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;IF)V",at=@At("HEAD"),cancellable=true)
    private void miningrhythms$render(BlockDisplayEntityRenderState state,MatrixStack matrices,OrderedRenderCommandQueue queue,int light,float delta,CallbackInfo ci){
        var style=((StageRender.State)state).miningrhythms$style();
        if(style!=null){StageRender.render(state,matrices,queue,style);ci.cancel();}
    }
}
