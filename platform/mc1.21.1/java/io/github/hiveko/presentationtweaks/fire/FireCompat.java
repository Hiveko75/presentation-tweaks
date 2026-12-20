package io.github.hiveko.presentationtweaks.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * No floating fire, what differs between Minecraft versions (1.21.1): the offset function is handed the world it is
 * asked for (the chunk builder's own copy while a chunk is built), and the world is drawn again through the level
 * renderer, as F3 + A does.
 */
public final class FireCompat {
    /** Sodium is handed the world by the game's own call here, so there is no hook into its chunk builder. */
    public static final boolean SODIUM_HOOK = false;

    private FireCompat() {}

    public static BlockBehaviour.OffsetFunction offsetFunction() {
        return (state, level, pos) -> TightFire.offset(state, level, pos);
    }

    public static void redrawWorld(Minecraft mc) {
        mc.levelRenderer.allChanged();
    }
}
