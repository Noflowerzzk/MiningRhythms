package cn.noflowerzzk.miningrhythms.world;

import cn.noflowerzzk.miningrhythms.mixin.*;
import com.mojang.blaze3d.pipeline.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import java.util.*;

/** Alpha-blended block textures in time order. World depth is respected; notes don't write depth. */
public final class StageRender {
    public record Style(float alpha,int rank,float brightness){}
    public interface State {Style miningrhythms$style();void miningrhythms$style(Style style);}
    private static final Map<Integer,Style> STYLES=new HashMap<>();
    private static final Map<Integer,RenderLayer> LAYERS=new HashMap<>();
    private static RenderPipeline pipeline;
    private static long outlineDraws;
    public static long outlineDraws(){return outlineDraws;}
    public static void style(int id,Style style){STYLES.put(id,style);}
    public static Style style(int id){return STYLES.get(id);}
    public static void remove(int id){STYLES.remove(id);}
    private static RenderLayer layer(int rank){
        if(pipeline==null)pipeline=RenderPipeline.builder(PipelineAccess.miningrhythms$emissive())
            .withLocation(net.minecraft.util.Identifier.of("miningrhythms","pipeline/note_priority")).withBlend(BlendFunction.TRANSLUCENT)
            .withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING").withCull(false).withDepthWrite(false).build();
        return LAYERS.computeIfAbsent(rank,k->RenderLayerAccess.miningrhythms$create("miningrhythms_note_"+k,
            RenderSetup.builder(pipeline).texture("Sampler0",SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE,RenderLayers.BLOCK_SAMPLER)
                .translucent().build()));
    }
    public static void render(BlockDisplayEntityRenderState state,MatrixStack matrices,OrderedRenderCommandQueue queue,Style style){
        if(style.alpha()<=.001)return;
        var model=MinecraftClient.getInstance().getBlockRenderManager().getModel(state.data.blockState());
        var quads=new ArrayList<net.minecraft.client.render.model.BakedQuad>();
        for(var part:model.getParts(Random.create(0))){quads.addAll(part.getQuads(null));for(Direction face:Direction.values())quads.addAll(part.getQuads(face));}
        // Distinct fallback buffers flush in queue order, so an imminent note wins an overlap.
        queue.getBatchingQueue(1000-style.rank()).submitCustom(matrices,layer(style.rank()),(entry,vertices)->{
            for(var quad:quads){float shade=style.brightness()*(quad.face()==Direction.UP?1:quad.face()==Direction.DOWN?.65f:.86f);
                vertices.quad(entry,quad,shade,shade,shade,style.alpha(),LightmapTextureManager.MAX_LIGHT_COORDINATE,OverlayTexture.DEFAULT_UV);}
            // Native Glowing flag supplies the render state's outline color. Use Minecraft's
            // outline framebuffer and post effect, even though the main body uses priority blending.
            if(state.hasOutline()){
                var outlines=MinecraftClient.getInstance().getBufferBuilders().getOutlineVertexConsumers();
                outlines.setColor(state.outlineColor);
                var outline=outlines.getBuffer(RenderLayers.outlineNoCull(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE));
                for(var quad:quads)outline.quad(entry,quad,1,1,1,1,LightmapTextureManager.MAX_LIGHT_COORDINATE,OverlayTexture.DEFAULT_UV);
                outlineDraws++;
            }
        });
    }
}
