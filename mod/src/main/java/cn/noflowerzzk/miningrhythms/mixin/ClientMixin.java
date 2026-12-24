package cn.noflowerzzk.miningrhythms.mixin;

import cn.noflowerzzk.miningrhythms.MiningRhythms;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class ClientMixin {
    @Inject(method="render",at=@At("RETURN"))
    private void miningrhythms$screenshot(boolean tick,CallbackInfo ci){cn.noflowerzzk.miningrhythms.world.WorldPlay.afterRender();}
    @Unique private boolean miningrhythms$pressed;
    @Unique private boolean miningrhythms$smokeStarted;
    @Inject(method="tick",at=@At("TAIL"))
    private void miningrhythms$shortcut(CallbackInfo ci){
        var client=(MinecraftClient)(Object)this;
        cn.noflowerzzk.miningrhythms.world.WorldPlay.tick();
        if(MiningRhythms.library==null)return;
        boolean pressed=GLFW.glfwGetKey(client.getWindow().getHandle(),GLFW.GLFW_KEY_F8)==GLFW.GLFW_PRESS;
        if(pressed&&!miningrhythms$pressed&&client.currentScreen==null&&!cn.noflowerzzk.miningrhythms.world.WorldPlay.isPlaying())MiningRhythms.open(null);
        miningrhythms$pressed=pressed;
        if(MiningRhythms.SMOKE&&!miningrhythms$smokeStarted&&client.currentScreen instanceof TitleScreen&&client.getOverlay()==null){
            miningrhythms$smokeStarted=true;MiningRhythms.open(client.currentScreen);
        }
    }
}
