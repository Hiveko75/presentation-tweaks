package io.github.hiveko.presentationtweaks.screen;

import java.util.ArrayList;
import java.util.List;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import io.github.hiveko.presentationtweaks.light.ExplosionLightSettings;
import io.github.hiveko.presentationtweaks.skyfade.config.HorizonFadeRows;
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
 * The settings screen, built on the game's own options screen (the one Video Settings uses): a title, the settings
 * in four groups with a heading each, two columns, a list that scrolls when the window is short, and Done. The same
 * layout as Convenience Tweaks' settings screen (Hiveko, 29 December 2026: "Group the settings logicall by function
 * like in convenience tweaks"). Where a label is too long for a column in the game's language (measured with the
 * game's font, with its longest value), that pair of settings gets a full-width row each instead ({@link #rows}).
 * <ul>
 *   <li>Picture: anti-aliasing (steps through Off, Medium and High), no floating fire, name tag background, own
 *       effect particles;</li>
 *   <li>Light: glowing armor trims, explosion light, sun and moon halo;</li>
 *   <li>Bloom: its strength slider over the full width, then its switches, greyed out while the slider is at
 *       Off;</li>
 *   <li>Horizon fade: the sky fade, with its settings in the list ({@link HorizonFadeRows}); it had a screen of its
 *       own before.</li>
 * </ul>
 * Each button's tooltip says what the setting does. A button that names what the tweak takes away shows OFF while
 * the tweak is on ({@link Tweaks#SHOWN_INVERTED}). A change is written to the settings file and used at once, except
 * the two sliders: the bloom's value is written and the horizon fade's used when the screen closes (or is replaced
 * by another screen). A setting whose tweak cannot work here is greyed out with the reason
 * ({@link Tweaks#unavailable}). Opened from Mod Menu's Configure button ({@link ModMenuEntry}). Only the game's own
 * widgets are used, so the screen follows resource packs.
 */
public class TweaksScreen extends OptionsSubScreen {
    /** As wide as the game's own full-width option buttons (two columns and the gap between them). */
    private static final int FULL_WIDTH = 310;
    /** One column. The game's own are 150; these are as wide as Convenience Tweaks', so longer labels still fit. */
    private static final int HALF_WIDTH = 155;
    /** What a button keeps free around its text (the game: 2 on each side), and 2 more so a label never touches. */
    private static final int TEXT_MARGIN = 6;

    private static final List<String> PICTURE = List.of(Tweaks.FXAA, Tweaks.TIGHT_FIRE, Tweaks.CLEAN_NAME_TAGS,
            Tweaks.HIDE_OWN_EFFECT_PARTICLES);
    private static final List<String> LIGHT = List.of(Tweaks.GLOWING_TRIMS, ExplosionLightSettings.KEY, SkyHalo.KEY);
    /** The bloom's switches, under its slider. */
    private static final List<String> BLOOM = List.of(BloomSettings.DARK_KEY, BloomSettings.FAR_KEY, BloomSettings.SKY_KEY,
            BloomSettings.ITEMS_KEY, BloomSettings.PARTICLES_KEY, BloomSettings.CREATURES_KEY, BloomSettings.PACK_KEY);

    private final HorizonFadeRows horizonFade = new HorizonFadeRows();
    /** Done or Esc was used: {@link #onClose} loads the resources itself if a change needs it. */
    private boolean closing;
    private final List<AbstractWidget> bloomRows = new ArrayList<>();

    public TweaksScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("presentation-tweaks.title"));
    }

    @Override
    protected void addOptions() {
        group("picture", PICTURE);
        group("light", LIGHT);

        header("bloom");
        list.addSmall(List.<AbstractWidget>of(new BloomSlider(FULL_WIDTH)));
        this.bloomRows.clear();
        this.bloomRows.addAll(rows(BLOOM));
        updateBloomRows();

        header("horizon_fade");
        this.horizonFade.add(list, font);
    }

    private void header(String group) {
        ScreenCompat.header(list, font, FULL_WIDTH, Component.translatable("presentation-tweaks.group." + group));
    }

    /** A heading and its settings. */
    private void group(String name, List<String> keys) {
        header(name);
        rows(keys);
    }

    /**
     * Adds settings to the list two to a row. A pair of which one label does not fit a column, in this language and
     * with its longest value, gets two full-width rows instead, so no label has to scroll inside its button.
     * Returns the buttons.
     */
    private List<AbstractWidget> rows(List<String> keys) {
        List<AbstractWidget> buttons = new ArrayList<>();
        for (int i = 0; i < keys.size(); i += 2) {
            String left = keys.get(i);
            String right = i + 1 < keys.size() ? keys.get(i + 1) : null;
            if (fitsColumn(left) && (right == null || fitsColumn(right))) {
                List<AbstractWidget> row = new ArrayList<>();
                row.add(button(left, HALF_WIDTH));
                if (right != null) row.add(button(right, HALF_WIDTH));
                list.addSmall(row);
                buttons.addAll(row);
            } else {
                for (String key : right == null ? List.of(left) : List.of(left, right)) {
                    Button wide = button(key, FULL_WIDTH);
                    list.addSmall(List.<AbstractWidget>of(wide));
                    buttons.add(wide);
                }
            }
        }
        return buttons;
    }

    /** Whether a setting's label fits a column's button with each of the values it can show. */
    private boolean fitsColumn(String key) {
        Component name = Component.translatable("presentation-tweaks.option." + key);
        List<Component> values = Tweaks.FXAA.equals(key)
                ? List.of(CommonComponents.OPTION_OFF, Component.translatable("presentation-tweaks.value." + Fxaa.VALUES.get(Fxaa.MEDIUM)),
                        Component.translatable("presentation-tweaks.value." + Fxaa.VALUES.get(Fxaa.HIGH)))
                : List.of(CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF);
        for (Component value : values) {
            if (font.width(CommonComponents.optionNameValue(name, value)) > HALF_WIDTH - TEXT_MARGIN) return false;
        }
        return true;
    }

    /** The bloom's switches do nothing while the bloom is off or cannot work here: grey them out. So does the sun's
     * and the moon's while their halo is on. */
    private void updateBloomRows() {
        boolean on = BloomSettings.percent() > 0 && Tweaks.unavailable(BloomSettings.KEY) == null;
        for (int i = 0; i < this.bloomRows.size(); i++) {
            this.bloomRows.get(i).active = on && !(BLOOM.get(i).equals(BloomSettings.SKY_KEY) && SkyHalo.on());
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.horizonFade.tick();
    }

    @Override
    public void onClose() {
        this.closing = true;
        super.onClose();
        // after the screen is gone: the horizon fade's slider is used now, with one resource reload if it needs one
        this.horizonFade.apply();
        HorizonFadeRows.reloadIfNeeded();
    }

    @Override
    public void removed() {
        BloomSettings.save();
        // also when the screen goes without being closed: written here
        this.horizonFade.apply();
        super.removed();
        // Another screen took this one's place (the player died, the server ended the connection). The reload a
        // change needs is not done from inside that switch of screens: it is queued, and looked at again when the
        // game next runs its queued work.
        if (!this.closing && HorizonFadeRows.reloadPending()) ScreenCompat.later(TweaksScreen::reloadAfterReplaced);
    }

    /**
     * The reload that a screen which was replaced, not closed, left behind. Done in a world that is being played and
     * in the menus. Not while a world is being left (in every game version this jar is built for, the game lets go
     * of the game mode and the world before it shows the next screen, and of the player after it): the change stays
     * noted, and the next settings screen that closes loads the resources.
     */
    private static void reloadAfterReplaced() {
        Minecraft mc = Minecraft.getInstance();
        boolean playing = mc.level != null && mc.player != null && mc.gameMode != null;
        boolean menus = mc.level == null && mc.player == null;
        if (playing || menus) HorizonFadeRows.reloadIfNeeded();
    }

    /**
     * The bloom's strength, from Off to 100%. The value is used while the slider is dragged and written to the
     * settings file when the screen closes ({@link #removed}). Crossing between Off and on redraws the world, because
     * the lights are marked when a chunk is built.
     */
    private class BloomSlider extends AbstractSliderButton {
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
                updateBloomRows();
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) io.github.hiveko.presentationtweaks.fire.FireCompat.redrawWorld(mc);
            }
        }
    }

    private Button button(String key, int width) {
        Component why = Tweaks.unavailable(key);
        Button button = Button.builder(label(key), b -> {
            // anti-aliasing steps through its three values; every other button is a switch
            if (Tweaks.FXAA.equals(key)) Tweaks.cycleFxaa();
            else Tweaks.set(key, !Tweaks.isOn(key));
            b.setMessage(label(key));
            if (SkyHalo.KEY.equals(key)) updateBloomRows();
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
        MutableComponent text = Component.translatable("presentation-tweaks.option." + key + ".tooltip");
        if (why != null) text = text.append("\n\n").append(why);
        return text;
    }
}
