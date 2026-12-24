package cn.noflowerzzk.miningrhythms.mixin;
import cn.noflowerzzk.miningrhythms.world.WorldPlay;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(InGameHud.class)
public class HudMixin {
    @Inject(method="renderStatusBars",at=@At("HEAD"),cancellable=true)
    private void miningrhythms$hideSurvivalBars(DrawContext ctx,CallbackInfo ci){if(WorldPlay.isPlaying())ci.cancel();}
    @Inject(method="render",at=@At("TAIL"))
    private void miningrhythms$hud(DrawContext ctx,RenderTickCounter counter,CallbackInfo ci){WorldPlay.hud(ctx);}
}
