package cn.noflowerzzk.miningrhythms.mixin;

import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.decoration.Brightness;
import net.minecraft.util.math.AffineTransformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DisplayEntity.class)
public interface DisplayAccess {
    @Invoker("setTransformation") void miningrhythms$transform(AffineTransformation transform);
    @Invoker("setBrightness") void miningrhythms$brightness(Brightness brightness);
    @Invoker("setDisplayWidth") void miningrhythms$width(float width);
    @Invoker("setDisplayHeight") void miningrhythms$height(float height);
    @Invoker("setBillboardMode") void miningrhythms$billboard(DisplayEntity.BillboardMode mode);
}
