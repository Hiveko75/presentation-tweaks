package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache;
import io.github.hiveko.presentationtweaks.bloom.BloomSprites;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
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
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** Piggyback on the existing chunk mesh build. Continuity marks its exact overlay quads emissive(true).
 * Bits 5/6/7 of the compact 20-byte vertex material byte are unused in the Sodium builds the bloom accepts (Sodium itself
 * uses bits 0 to 2). 0x80: an emissive quad. 0x40: a known light texture, where the brighter texels glow. 0x40 with
 * 0x20: a torch, where only the brightest texels glow, so the handle does not. 0xC0: lava. 0x20 alone: a list
 * texture at half strength. 0xA0: a list texture judged by its own colour (see pt$ownColourSprites).
 * 0xE0: half-strength magma with the sky light outside the face.
 * Bits 3 and 4 are unused by those Sodium builds too and say how strong a list texture glows: 0x08 a quarter, 0x10 one
 * and a half times, 0x18 three quarters (see pt$strength). They are written with a list texture's mark only.
 * With an emissive quad or magma (0x80 or 0xE0) the same two bits hold how much sky light the place really has,
 * in four steps (see pt$skyStep), for "only in the dark".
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
    @Unique private static final Set<String> pt$nativeSprites = Set.of(
            "block/torch", "block/soul_torch", "block/redstone_torch", "block/copper_torch",
            "block/lantern", "block/soul_lantern", "block/copper_lantern", "block/exposed_copper_lantern",
            "block/weathered_copper_lantern", "block/oxidized_copper_lantern",
            "block/glowstone", "block/sea_lantern", "block/shroomlight", "block/redstone_lamp_on",
            "block/ochre_froglight_side", "block/ochre_froglight_top",
            "block/verdant_froglight_side", "block/verdant_froglight_top",
            "block/pearlescent_froglight_side", "block/pearlescent_froglight_top",
            "block/end_rod", "block/campfire_fire", "block/soul_campfire_fire",
            // fire and soul fire: every texel of these textures is flame
            "block/fire_0", "block/fire_1", "block/soul_fire_0", "block/soul_fire_1",
            // the bright core of the beacon (its beam is not a block face), and the lit copper bulbs, whole faces
            "block/beacon",
            "block/copper_bulb_lit", "block/copper_bulb_lit_powered",
            "block/exposed_copper_bulb_lit", "block/exposed_copper_bulb_lit_powered",
            "block/weathered_copper_bulb_lit", "block/weathered_copper_bulb_lit_powered",
            "block/oxidized_copper_bulb_lit", "block/oxidized_copper_bulb_lit_powered");
    /**
     * List textures of which only the brightest texels glow, judged on the texture's own colour (the rule torches
     * get): a light set into something that must stay dark. The fire in a lit furnace, blast furnace and smoker, the
     * berries of glow berries, the specks of redstone ore (the block gives light only while it is lit), the embers
     * of campfire logs, the bright parts of a charged respawn anchor. Measured on the game's textures: 3 to 15% of
     * the texels.
     */
    @Unique private static final Set<String> pt$strictSprites = Set.of(
            "block/furnace_front_on", "block/blast_furnace_front_on", "block/smoker_front_on",
            "block/cave_vines_lit", "block/cave_vines_plant_lit",
            "block/redstone_ore", "block/deepslate_redstone_ore",
            "block/campfire_log_lit", "block/soul_campfire_log_lit",
            "block/respawn_anchor_top", "block/respawn_anchor_side1", "block/respawn_anchor_side2",
            "block/respawn_anchor_side3", "block/respawn_anchor_side4");
    /**
     * List textures that glow at half strength (Hiveko, after the tenth test build: lower). The magma block: its
     * cracks glow, its crust a little. The jack o'lantern: a whole texture, because the rule cannot tell the carved
     * face from the pumpkin's skin.
     */
    @Unique private static final Set<String> pt$weakSprites = Set.of("block/magma", "block/jack_o_lantern");
    /**
     * List textures judged by their own colour and not by the light on the face, and glowing by their own colour too.
     * Candles and sea pickles come one to four in a block and give more light the more there are, so by the ordinary
     * rule one candle in the dark hardly counted while four glowed fully. Here every one glows alike, in a cave and
     * in daylight. Whole textures: wax and warm top (a candle's flame is a particle), pickle and tip. The dry sea pickle gives no light and is not tagged.
     */
    @Unique private static final Set<String> pt$ownColourSprites = Set.of(
            "block/sea_pickle",
            // give little light, so the light on their own faces says little: amethyst cluster and buds. Glow lichen
            // was here too and is off the list altogether since 29 December (Hiveko: "switch off glow lichen
            // completely"): judged by its own colour it glowed the same in a pitch-dark cave, also at the weakest step.
            "block/amethyst_cluster", "block/large_amethyst_bud", "block/medium_amethyst_bud",
            "block/small_amethyst_bud",
            "block/candle_lit", "block/white_candle_lit", "block/orange_candle_lit", "block/magenta_candle_lit",
            "block/light_blue_candle_lit", "block/yellow_candle_lit", "block/lime_candle_lit",
            "block/pink_candle_lit", "block/gray_candle_lit", "block/light_gray_candle_lit", "block/cyan_candle_lit",
            "block/purple_candle_lit", "block/blue_candle_lit", "block/brown_candle_lit", "block/green_candle_lit",
            "block/red_candle_lit", "block/black_candle_lit");

    /**
     * List textures at a quarter of the strength, the weakest step there is. Amethyst cluster and buds (Hiveko, after
     * the eleventh test build: "amethyst to glow less", half; after the twelfth: "can the amethysts glow even less?",
     * a quarter). Glow lichen was at this step for one evening (28 December) and is not tagged at all any more.
     */
    @Unique private static final Set<String> pt$fainterSprites = Set.of(
            "block/amethyst_cluster", "block/large_amethyst_bud", "block/medium_amethyst_bud",
            "block/small_amethyst_bud");
    /**
     * List textures at one and a half times the strength. The hanging lanterns: plain, soul and the four copper ones
     * (Hiveko: "make lanterns glow a bit stonger"). Not the sea lantern. Glow lichen was here until it moved to the
     * weakest step.
     */
    @Unique private static final Set<String> pt$strongerSprites = Set.of(
            "block/lantern", "block/soul_lantern", "block/copper_lantern", "block/exposed_copper_lantern",
            "block/weathered_copper_lantern", "block/oxidized_copper_lantern");

    /**
     * The strength bits of a list texture. Lit candles, all seventeen, glow at three quarters (Hiveko: "candles a
     * bit less"); they are the only list textures whose name ends this way.
     */
    @Unique
    private static int pt$strength(String path) {
        if (pt$fainterSprites.contains(path)) return 0x08;
        if (pt$strongerSprites.contains(path)) return 0x10;
        return path.endsWith("candle_lit") ? 0x18 : 0;
    }

    @Inject(method = "renderModel", at = @At("HEAD"), require = 1)
    private void pt$emitter(BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        pt$tagBlock = BloomPass.meshTagging();
        pt$emittingBlock = pt$tagBlock && state.getLightEmission() > 0;
        pt$torch = pt$emittingBlock && state.getBlock() instanceof BaseTorchBlock;
        pt$magma = pt$emittingBlock && state.getBlock() instanceof MagmaBlock;
        pt$fullBright = pt$tagBlock && state.emissiveRendering();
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

    /** The game's own emissive textures (the models "cross_emissive" and its potted form): firefly bush, open eyeblossom. */
    @Unique
    private static boolean pt$gameEmissive(TextureAtlasSprite sprite) {
        if (sprite == null) return false;
        Identifier name = sprite.contents().name();
        return name.getNamespace().equals("minecraft")
                && (name.getPath().equals("block/firefly_bush_emissive") || name.getPath().equals("block/open_eyeblossom_emissive"));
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

    @ModifyExpressionValue(method = "bufferQuad", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;bits()I"), require = 1)
    private int pt$markEmission(int bits, @Local(argsOnly = true) MutableQuadViewImpl quad,
                               @Local(argsOnly = true) Material material, @Local TextureAtlasSprite sprite) {
        if (!pt$tagBlock || material.isTranslucent()) return bits;
        if (quad.emissive()) {
            // Even with pack textures off, keep the overlay on a light source and the game's own emissive faces.
            if (pt$emittingBlock || BloomSettings.packTextures() || pt$gameEmissive(sprite))
                return bits | 0x80 | (pt$skyStep(quad) << 3);
            return bits;
        }
        if (pt$torch) return bits | 0x60;
        if (!pt$emittingBlock || sprite == null) return bits;
        Identifier name = sprite.contents().name();
        if (!name.getNamespace().equals("minecraft")) return bits;
        int kind = pt$spriteBits(name.getPath());
        if (pt$magma && kind == 0x20) return bits | 0xE0 | (pt$skyStep(quad) << 3);
        return bits | kind;
    }

    @Unique
    private static int pt$spriteBits(String path) {
        if (path.equals("block/lava_still")) return 0xC0;
        int kind = pt$nativeSprites.contains(path) ? 0x40 : pt$weakSprites.contains(path) ? 0x20
                : pt$strictSprites.contains(path) ? 0x60 : pt$ownColourSprites.contains(path) ? 0xA0 : 0;
        return kind == 0 ? 0 : kind | pt$strength(path);
    }
}
