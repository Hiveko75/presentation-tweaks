package io.github.hiveko.presentationtweaks.screen;

import java.util.List;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The settings screen, built on the game's own options screen (the one Video Settings uses): a title, one wide
 * button per switch in a list that scrolls when the window is short, and Done. Each button's tooltip says what the
 * switch does. The anti-aliasing button steps through Off, Low, Medium and High. A button that names what its
 * tweak takes away shows OFF while the tweak is on ({@link Tweaks#SHOWN_INVERTED}). A change is written to the
 * settings file and used at once. A switch whose tweak cannot work here is greyed out with the reason
 * ({@link Tweaks#unavailable}). Opened from Mod Menu's Configure button ({@link ModMenuEntry}). Only the game's
 * own widgets are used, so the screen follows resource packs.
 * <p>
 * The same code as Convenience Tweaks' settings screen, without groups while there are few switches.
 */
public class TweaksScreen extends OptionsSubScreen {
    /** As wide as the game's own full-width option buttons (two columns of 150 and the gap of 10). */
    private static final int BUTTON_WIDTH = 310;

    public TweaksScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("presentation-tweaks.title"));
    }

    @Override
    protected void addOptions() {
        // one button per row: a row of the game's list holds up to two widgets, and a single wide one fills it
        for (String key : Tweaks.KEYS) list.addSmall(List.<AbstractWidget>of(button(key)));
    }

    private static Button button(String key) {
        Component why = Tweaks.unavailable(key);
        Button button = Button.builder(label(key), b -> {
            // anti-aliasing steps through its four values; every other button is a switch
            if (Tweaks.FXAA.equals(key)) Tweaks.cycleFxaa();
            else Tweaks.set(key, !Tweaks.isOn(key));
            b.setMessage(label(key));
        }).width(BUTTON_WIDTH).tooltip(Tooltip.create(tooltip(key, why))).build();
        button.active = why == null;
        return button;
    }

    private static Component label(String key) {
        Component name = Component.translatable("presentation-tweaks.option." + key);
        if (Tweaks.FXAA.equals(key)) {
            int level = Tweaks.fxaaLevel();
            Component shown = level == Fxaa.OFF ? CommonComponents.OPTION_OFF
                    : Component.translatable("presentation-tweaks.value." + Fxaa.VALUES.get(level));
            return CommonComponents.optionNameValue(name, shown);
        }
        boolean on = Tweaks.isOn(key);
        // a button that names what the tweak removes shows OFF while the tweak is on
        if (Tweaks.SHOWN_INVERTED.contains(key)) on = !on;
        Component value = on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        return CommonComponents.optionNameValue(name, value);
    }

    private static Component tooltip(String key, Component why) {
        MutableComponent text = Component.translatable("presentation-tweaks.option." + key + ".tooltip");
        if (why != null) text = text.append("\n\n").append(why);
        return text;
    }
}
