package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache;
import io.github.hiveko.presentationtweaks.bloom.BloomFaceRules;
import io.github.hiveko.presentationtweaks.bloom.BloomSprites;
import io.github.hiveko.presentationtweaks.bloom.PlaceLight;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Piggyback on the existing chunk mesh build. Continuity marks its exact overlay quads emissive(true).
 * Which face glows and how is decided in {@link BloomFaceRules}, for every Minecraft version.
 * Bits 5/6/7 of the compact 20-byte vertex material byte are unused in the Sodium builds the bloom accepts (Sodium itself
 * uses bits 0 to 2). 0x80: an emissive quad. 0x40: a known light texture, where the brighter texels glow. 0x40 with
 * 0x20: a torch, where only the brightest texels glow, so the handle does not. 0xC0: lava. 0x20 alone: a list
 * texture at half strength. 0xA0: a list texture judged by its own colour (see BloomFaceRules).
 * 0xE0: half-strength magma with the sky light outside the face.
 * Bits 3 and 4 are unused by those Sodium builds too and say how strong a list texture glows: 0x08 a quarter, 0x10 one
 * and a half times, 0x18 three quarters (see BloomFaceRules). They are written with a list texture's mark only.
 * With an emissive quad or magma (0x80 or 0xE0) the same two bits hold how much sky light the place really has,
 * in four steps (see pt$skyStep), for "only in the dark".
 * On this version Sodium can move a see-through face to a solid layer late and then works the byte out anew, so the
 * mark is added where the finished face is written, and by the layer it really goes into.
 * Only tag while an eligible world is rendering. No extra vertex fields, texture lookup or world traversal. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class BloomQuadMixin extends AbstractBlockRenderContext {
    // Use Sodium's lighting and local chunk copy on the mesh worker.
    @Unique private BlockPos.MutableBlockPos pt$outside;
    @Unique private boolean pt$magma;
    /** The block state asks for full brightness: magma, and a sculk sensor while it is active. */
    @Unique private boolean pt$fullBright;
    @Unique private boolean pt$emittingBlock;
    @Unique private boolean pt$tagBlock;
    /** A lit torch of any kind (standing or on a wall; plain, soul, copper, redstone): marked whatever its textures are
     * called, because resource packs give torches textures of their own (Weskerson's Torches, Better Torches). */
    @Unique private boolean pt$torch;

    @Inject(method = "renderModel", at = @At("HEAD"), require = 1)
    private void pt$emitter(BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        pt$tagBlock = BloomPass.meshTagging();
        pt$emittingBlock = pt$tagBlock && state.getLightEmission() > 0;
        pt$torch = pt$emittingBlock && state.getBlock() instanceof BaseTorchBlock;
        pt$magma = pt$emittingBlock && state.getBlock() instanceof MagmaBlock;
        pt$fullBright = pt$tagBlock && PlaceLight.fullBright(state, this.slice, pos);
    }

    /**
     * A torch face that is translucent only by a hair goes into the cut-out layer. The game puts a face into the
     * translucent layer when any texel of it has an alpha between 1 and 254, and a pack can use an alpha just under
     * 255 as a signal for its own shaders (Weskerson's Torches gives the burning head 252). The translucent layer is
     * blended, so the bloom mark cannot be written there. In the cut-out layer the face looks nearly the same (texels this
     * close to opaque lose at most 3% of what was behind them) and can glow. Hiveko, 28 December: keep this.
     * Kept narrow, because the change is in the mesh and so also in frames that draw without bloom: only lit torches,
     * only while meshes are tagged at all, only textures that are nearly opaque in every texel (answered when the
     * texture was loaded, see BloomSprites), and only faces whose own vertex colours are fully opaque. A torch face
     * with really soft texels or a see-through tint keeps its layer.
     */
    @ModifyVariable(method = "bufferQuad", at = @At("HEAD"), argsOnly = true, require = 1)
    private Material pt$torchLayer(Material material, @Local(argsOnly = true) MutableQuadViewImpl quad) {
        if (pt$torch && material.isTranslucent() && pt$opaqueVertices(quad)) {
            TextureAtlasSprite sprite = quad.sprite(SpriteFinderCache.forBlockAtlas());
            if (sprite != null && BloomSprites.nearlyOpaque(sprite.contents()))
                return DefaultMaterials.forChunkLayer(ChunkSectionLayer.CUTOUT);
        }
        return material;
    }

    @Unique
    private static boolean pt$opaqueVertices(MutableQuadViewImpl quad) {
        for (int vertex = 0; vertex < 4; vertex++) {
            if ((quad.baseColor(vertex) >>> 24) != 0xFF) return false;
        }
        return true;
    }

    /**
     * The sky light of the place an emissive quad is in, as one of four steps: 0 none (sky light 0 to 2), 1 (3 to 7),
     * 2 (8 to 12), 3 open sky (13 to 15). Sodium draws an emissive quad at full light, sky light included, so for
     * "only in the dark" such a face read like the open sky wherever it was: a pack's glowing ore or glow berries
     * did not glow in a cave by day and did at night (Hiveko, 29 December). Sodium works the real light of every quad
     * out before it overwrites an emissive one's (shadeQuad, then bufferQuad, in processQuad), and that is still in
     * quadLightData here. The brightest of the four corners counts.
     */
    @Unique
    private int pt$skyStep(MutableQuadViewImpl quad) {
        // Such a block state is drawn at full light even before a pack overlay is applied, so the light of its quads
        // says nothing about the place.
        if (pt$fullBright) {
            var face = quad.getCullFace();
            if (face == null) face = quad.getNominalFace();
            if (face != null) {
                if (pt$outside == null) pt$outside = new BlockPos.MutableBlockPos();
                pt$outside.setWithOffset(this.pos, face);
                // A sensor's inner faces can point at a wall, so the light in the block's own place counts too. Magma
                // is solid and has none.
                int place = Math.max(this.slice.getBrightness(LightLayer.SKY, this.pos),
                        this.slice.getBrightness(LightLayer.SKY, pt$outside));
                return (place + 2) / 5;
            }
        }
        int[] light = this.quadLightData.lm;
        int sky = 0;
        for (int vertex = 0; vertex < 4; vertex++) sky = Math.max(sky, (light[vertex] >> 20) & 0xF);
        return (sky + 2) / 5;
    }

    @ModifyArg(method = "bufferQuad", index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V"))
    private int pt$markEmission(int bits, @Local(argsOnly = true) MutableQuadViewImpl quad,
                               @Local(ordinal = 0) TerrainRenderPass pass, @Local TextureAtlasSprite sprite) {
        if (!pt$tagBlock || pass.isTranslucent()) return bits;
        boolean emissive = quad.emissive();
        if (!emissive && !pt$emittingBlock) return bits;
        Identifier name = sprite == null ? null : sprite.contents().name();
        int mark = BloomFaceRules.mark(emissive, pt$emittingBlock, pt$torch, pt$magma,
                name == null ? null : name.getNamespace(), name == null ? null : name.getPath());
        if ((mark & BloomFaceRules.WITH_SKY) != 0) mark = mark & 0xFF | (pt$skyStep(quad) << 3);
        return bits | mark;
    }
}
