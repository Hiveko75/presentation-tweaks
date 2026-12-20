package io.github.hiveko.presentationtweaks.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * No floating fire, what differs between Minecraft versions (1.21.11): the offset function is not told which world to
 * look in, so the renderers that are hooked bring their own ({@code mixin.fire}) and the function itself only
 * answers on the game's own thread ({@code TightFire.offsetWithoutWorld}). The world is drawn again through
 * the level renderer, as F3 + A does.
 */
public final class FireCompat {
    /** With Sodium installed, the shift in chunks comes from the hook into its builder (SodiumFireOffsetMixin). */
    public static final boolean SODIUM_HOOK = true;

    private FireCompat() {}

    public static BlockBehaviour.OffsetFunction offsetFunction() {
        return TightFire::offsetWithoutWorld;
    }

    public static void redrawWorld(Minecraft mc) {
        mc.levelRenderer.allChanged();
    }
}
