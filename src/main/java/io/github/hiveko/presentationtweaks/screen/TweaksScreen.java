package io.github.hiveko.presentationtweaks.screen;

import java.util.List;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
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
 * switch does. The sky fade shares its row with a button that opens its own settings. The anti-aliasing button steps through Off, Medium and High, and the bloom has a slider. A button that names what its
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
    /** One of the game's two columns. */
    private static final int HALF_WIDTH = 150;

    public TweaksScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("presentation-tweaks.title"));
    }

    @Override
    protected void addOptions() {
        // one button per row: a row of the game's list holds up to two widgets, and a single wide one fills it
        for (String key : Tweaks.KEYS) {
            list.addSmall(Tweaks.SKY_FADE.equals(key) ? skyFadeRow()
                    : BloomSettings.KEY.equals(key) ? List.<AbstractWidget>of(new BloomSlider(BUTTON_WIDTH))
                    : List.<AbstractWidget>of(button(key, BUTTON_WIDTH, () -> {})));
        }
    }

    /** The sky fade's switch and, beside it, the button to its settings, which only works while the switch is on. */
    private List<AbstractWidget> skyFadeRow() {
        Button settings = Button.builder(Component.translatable("presentation-tweaks.option.sky_fade.settings"),
                b -> SkyFadeScreen.open(this)).width(HALF_WIDTH).build();
        Runnable update = () -> settings.active = Tweaks.skyFade() && Tweaks.unavailable(Tweaks.SKY_FADE) == null;
        update.run();
        return List.of(button(Tweaks.SKY_FADE, HALF_WIDTH, update), settings);
    }

    /**
     * The bloom's strength, from Off to 100%. The value is used while the slider is dragged and written to the
     * settings file when the screen closes ({@link #removed}). Crossing between Off and on redraws the world, because
     * the lights are marked when a chunk is built.
     */
    private static class BloomSlider extends AbstractSliderButton {
        BloomSlider(int width) {
            super(0, 0, width, 20, label(BloomSettings.KEY), BloomSettings.percent() / 100.0);
            Component why = Tweaks.unavailable(BloomSettings.KEY);
            setTooltip(Tooltip.create(tooltip(BloomSettings.KEY, why)));
            active = why == null;
        }

        @Override
        protected void updateMessage() {
            setMessage(label(BloomSettings.KEY));
        }

        @Override
        protected void applyValue() {
            int before = BloomSettings.percent();
            int now = (int) Math.round(value * 100);
            if (now == before) return;
            boolean toggled = (before > 0) != (now > 0);
            // Enabling bloom starts the preload inside set(), so clear a previous failure first.
            if (toggled) FxaaCompat.retry();
            BloomSettings.set(now);
            if (toggled) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) io.github.hiveko.presentationtweaks.fire.FireCompat.redrawWorld(mc);
            }
        }
    }

    @Override
    public void removed() {
        BloomSettings.save();
        super.removed();
    }

    private static Button button(String key, int width, Runnable changed) {
        Component why = Tweaks.unavailable(key);
        Button button = Button.builder(label(key), b -> {
            // anti-aliasing steps through its three values; every other button is a switch
            if (Tweaks.FXAA.equals(key)) Tweaks.cycleFxaa();
            else Tweaks.set(key, !Tweaks.isOn(key));
            b.setMessage(label(key));
            changed.run();
        }).width(width).tooltip(Tooltip.create(tooltip(key, why))).build();
        button.active = why == null;
        return button;
    }

    private static Component label(String key) {
        Component name = Component.translatable("presentation-tweaks.option." + key);
        if (BloomSettings.KEY.equals(key)) {
            int pct = BloomSettings.percent();
            return CommonComponents.optionNameValue(name, pct == 0 ? CommonComponents.OPTION_OFF : Component.literal(pct + "%"));
        }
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
        // Minecraft 26.4 fades the terrain by itself (Improved Fog), so the sky fade does something else there
        String form = Tweaks.SKY_FADE.equals(key) && SkyFade.vanillaFog() ? ".tooltip_improved_fog" : ".tooltip";
        MutableComponent text = Component.translatable("presentation-tweaks.option." + key + form);
        if (why != null) text = text.append("\n\n").append(why);
        return text;
    }
}
