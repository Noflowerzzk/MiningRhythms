package cn.noflowerzzk.miningrhythms.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderPipelines.class)
public interface PipelineAccess {
    @Accessor("ENTITY_EMISSIVE_SNIPPET") static RenderPipeline.Snippet miningrhythms$emissive(){throw new AssertionError();}
}
