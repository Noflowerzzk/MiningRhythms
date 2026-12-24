package cn.noflowerzzk.miningrhythms.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityFlagAccess {
    @Invoker("setFlag") void miningrhythms$flag(int index,boolean value);
}
