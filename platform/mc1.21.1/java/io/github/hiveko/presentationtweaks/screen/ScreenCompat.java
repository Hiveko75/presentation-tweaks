package io.github.hiveko.presentationtweaks.screen;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;

/**
 * The two calls of the settings screen that Minecraft 1.21.1 has no equal name for (1.21.1: the list has no headings, and the queue has another name).
 */
final class ScreenCompat {
    private ScreenCompat() {}

    /** A heading in the list: a row of its own with the text in the middle. */
    static void header(OptionsList list, Font font, int width, Component text) {
        list.addSmall(List.<AbstractWidget>of(new StringWidget(width, 20, text, font)));
    }

    /** Queued, also from the game's own thread: it runs when the game next works through its queue. */
    static void later(Runnable task) {
        Minecraft.getInstance().tell(task);
    }
}
