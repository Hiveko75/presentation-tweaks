package io.github.hiveko.presentationtweaks.gui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;

final class MouseHooks {
    private MouseHooks() {}

    static void register() {
        ScreenEvents.BEFORE_INIT.register((client, screen, width, height) -> {
            ScreenMouseEvents.afterMouseClick(screen).register((s, mouseX, mouseY, button) -> ButtonFocus.afterClick(s));
            ScreenMouseEvents.afterMouseRelease(screen).register((s, mouseX, mouseY, button) -> ButtonFocus.afterRelease(s));
        });
    }
}
