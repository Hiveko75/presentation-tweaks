package io.github.hiveko.presentationtweaks.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.network.chat.Component;

/**
 * The two calls of the settings screen that Minecraft 1.21.1 has no equal name for (1.21.11 and 26.x).
 */
final class ScreenCompat {
    private ScreenCompat() {}

    /** A heading in the list. */
    static void header(OptionsList list, Font font, int width, Component text) {
        list.addHeader(text);
    }

    /** Queued, also from the game's own thread: it runs when the game next works through its queue. */
    static void later(Runnable task) {
        Minecraft.getInstance().schedule(task);
    }
}
