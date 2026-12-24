package cn.noflowerzzk.miningrhythms.mixin;
import cn.noflowerzzk.miningrhythms.world.WorldPlay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method="updateMouse",at=@At("TAIL"))
    private void miningrhythms$look(double time,CallbackInfo ci){WorldPlay.frame();}
    @Inject(method="onMouseButton",at=@At("HEAD"),cancellable=true)
    private void miningrhythms$hit(long window,MouseInput input,int action,CallbackInfo ci){
        var c=MinecraftClient.getInstance();
        if(window==c.getWindow().getHandle()&&c.currentScreen==null&&WorldPlay.isPlaying()&&input.button()==0){WorldPlay.click(action);ci.cancel();}
    }
}
