package io.github.hiveko.presentationtweaks.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * No floating fire, what differs between Minecraft versions (1.21.11): the offset function gets no world, so the game's
 * own world is asked (also from the threads that build chunks, which only read it), and the world is drawn again
 * through the level renderer, as F3 + A does.
 */
public final class FireCompat {
    private FireCompat() {}

    public static BlockBehaviour.OffsetFunction offsetFunction() {
        return (state, pos) -> TightFire.offset(state, Minecraft.getInstance().level, pos);
    }

    public static void redrawWorld(Minecraft mc) {
        mc.levelRenderer.allChanged();
    }
}
