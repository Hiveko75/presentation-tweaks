package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the explosion glows while it is a fireball (see {@link BloomParticles}). The game shows the puff's
 * pictures one after the other over its life; it glows during the first half of them and not during the second,
 * which a resource pack can draw as smoke (Fire Rekindled's pictures, in the packs' Vanilla Tweaks) and which with
 * the game's own white pictures would otherwise glow to the end.
 *
 * <p>While it glows the puff is at full colour. The game tints every puff a random grey between 40% and 100%,
 * which also dims a pack's fireball; the tint is put back when the smoke half starts.</p>
 *
 * <p>The game draws explosions at full light, and "only in the dark" goes by the sky light a particle is drawn
 * with, so a blast in a cave would count as daylit. While the puff glows it is drawn with full block light and
 * the sky light of the place it is in: it looks the same, since full block light is as bright as it gets.</p>
 *
 * <p>The Warden's sonic boom is a subclass of this particle and is left alone.</p>
 */
@Mixin(HugeExplosionParticle.class)
public abstract class BloomExplosionMixin extends SingleQuadParticle {
    @Unique private boolean pt$fire;
    @Unique private float pt$grey;

    protected BloomExplosionMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void pt$tag(CallbackInfo ci) {
        if (((Object) this).getClass() != HugeExplosionParticle.class) return;
        if (this.alpha != 1f || !BloomParticles.tagging()) return;
        this.pt$grey = this.rCol;
        this.pt$fire = true;
        this.rCol = 1f;
        this.gCol = 1f;
        this.bCol = 1f;
        this.alpha = BloomParticles.TAG;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void pt$smoke(CallbackInfo ci) {
        // the same split as the pictures: the second half starts where picture 8 of 16 would be shown
        if (this.pt$fire && this.age * 15 >= this.lifetime * 8) {
            this.pt$fire = false;
            this.rCol = this.pt$grey;
            this.gCol = this.pt$grey;
            this.bCol = this.pt$grey;
            this.alpha = 1f;
        }
    }

    @ModifyReturnValue(method = "getLightCoords", at = @At("RETURN"))
    private int pt$skyLight(int original) {
        if (!this.pt$fire) return original;
        BlockPos pos = BlockPos.containing(this.x, this.y, this.z);
        if (!this.level.hasChunkAt(pos)) return original;
        return LightCoordsUtil.pack(15, LightCoordsUtil.sky(LightCoordsUtil.getLightCoords(this.level, pos)));
    }
}
