package cn.noflowerzzk.miningrhythms.mixin;
import cn.noflowerzzk.miningrhythms.world.WorldPlay;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KeyboardInput.class)
public class KeyboardMixin extends Input {
    @Inject(method="tick",at=@At("TAIL"))
    private void miningrhythms$walkTest(CallbackInfo ci){if(WorldPlay.smokeWalking()){movementVector=new Vec2f(.22f,0);}}
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void miningrhythms$fixed(CallbackInfo ci){if(WorldPlay.controlsLocked()){playerInput=PlayerInput.DEFAULT;movementVector=Vec2f.ZERO;ci.cancel();}}
}
