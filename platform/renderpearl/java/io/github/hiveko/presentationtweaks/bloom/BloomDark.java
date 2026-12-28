package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Whether "only in the dark" is applied in the world now shown. The test reads the game's light map at a face's sky
 * light, and that is what the End's sky flashes raise: for the 5 to 19 seconds of a flash, every 30 seconds, the
 * light map there reads like open daylight and the glow of everything under the open sky went out (Hiveko, 28
 * December: "sometimes bloom does not work"). The End has no day, so a world with such flashes always counts as dark:
 * there the variants without the test are used, which exist anyway for the switch being off.
 */
public final class BloomDark {
    private BloomDark() {}

    public static boolean test() {
        if (!BloomSettings.onlyInTheDark()) return false;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc == null ? null : mc.level;
        return level == null || level.endFlashState() == null;
    }
}
