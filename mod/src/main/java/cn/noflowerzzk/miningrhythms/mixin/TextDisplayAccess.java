package cn.noflowerzzk.miningrhythms.mixin;

import net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TextDisplayEntity.class)
public interface TextDisplayAccess {
    @Invoker("setText") void miningrhythms$text(Text text);
    @Invoker("setBackground") void miningrhythms$background(int color);
    @Invoker("setLineWidth") void miningrhythms$lineWidth(int width);
}
