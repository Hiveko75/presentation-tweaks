package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.ArrayList;
import java.util.List;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The "Horizon fade" group of the settings screen (the sky fade; it had a screen of its own until 29 December
 * 2026). Its rows, in the game's option list:
 * <ul>
 *   <li>one slider over the full width: Off, then the fade width, 8 to 32 blocks. It stands for the switch
 *       {@code sky_fade} and for {@code sky_fade_width};</li>
 *   <li>in two columns: the thick fog blend (jars with DhFog), the clouds (jars with SkyExtras, and 26.4), and with
 *       Distant Horizons its biome fog switch and the slider for how thick that may get. The first two get a
 *       full-width row each where one of their labels is too long for a column in the game's language;</li>
 *   <li>over the full width, because their values are long: Sodium fog occlusion, Voxy's terrain in close fog (jars
 *       with DhFog) and, with Voxy installed, whether the terrain fade pauses with Voxy.</li>
 * </ul>
 * Only the rows that exist in this jar and with the installed mods are added. All rows but the slider are greyed
 * out while the slider is at Off. If the sky fade cannot work here (no Sodium, or the separate Sky Fade mod is still
 * installed) only the greyed-out slider is shown, with the reason.
 *
 * <p>Keep width, thick fog blend and cloud mode on this screen until it closes ({@link #apply}). A resource
 * reload while the screen is open must never compile an intermediate choice into Sodium's terrain shader.
 * The final changes share one reload ({@link #reloadIfNeeded}). The other rows take effect at once. They show and
 * switch what is set, also while the fade itself is still off; which of them can be clicked goes by where the
 * slider stands.
 */
public final class HorizonFadeRows {
    private static final int FULL = 310;
    private static final int HALF = 155;
    private static final int STEPS = SkyFadeConfig.MAX_BLOCKS / SkyFadeConfig.STEP_BLOCKS;
    /** In 5 % steps: the thickest the biome fog may get on Distant Horizons' terrain. */
    private static final int DH_MAX_STEPS = 20;

    /** Minecraft 26.4: the sky fade as an add-on to the game's Improved Fog. */
    private static final boolean VANILLA_FOG = SkyFade.vanillaFog();
    /** The Voxy hook is omitted when Atmospherics is installed. */
    private static final boolean ATMOSPHERICS = FabricLoader.getInstance().isModLoaded("atmospherics");
    /** Jars that can mix the clouds into the fade (26.3): the clouds row has three values there. */
    private static final boolean CLOUD_PICTURE = SkyFade.cloudPicture();
    /** The Voxy pause row is only shown with Voxy installed. */
    private static final boolean VOXY = FabricLoader.getInstance().isModLoaded("voxy");
    private static final boolean DISTANT_HORIZONS = FabricLoader.getInstance().isModLoaded("distanthorizons");

    private enum Occlusion { VOXY, PAUSED, KEPT_OFF, UNCHANGED }

    /** Why the sky fade cannot work in this game, or null. */
    private final Component why = Tweaks.unavailable(Tweaks.SKY_FADE);
    /** The slider: 0 is Off, 1 to {@link #STEPS} the width in half chunks. Kept over a rebuilt screen (window resized). */
    private int steps;
    private boolean onBefore;
    private int widthBefore;
    /** Where the slider stands for {@link #onBefore} and {@link #widthBefore}. */
    private int stepsBefore;
    private boolean blendBefore;
    private int cloudBefore;
    private boolean blend;
    private int cloudMode;
    /**
     * A written change still needs the resources loaded again. Not kept on the screen's own rows: a screen that is
     * replaced without being closed (the player dies, the server ends the connection) is thrown away, and the
     * reload went with it (Codex's review 103d6076).
     */
    private static boolean reloadPending;
    /** The rows that are greyed out at Off. */
    private final List<AbstractWidget> rows = new ArrayList<>();
    private Button thickFogButton;
    private Button voxyButton;
    private Button occlusionButton;
    private Occlusion displayedOcclusion;

    public HorizonFadeRows() {
        remember();
        this.steps = this.stepsBefore;
    }

    private void remember() {
        this.onBefore = Tweaks.skyFade();
        this.widthBefore = SkyFadeConfig.fadeWidth();
        // a width from the file that is none of the slider's four is shown as the nearest of them
        this.stepsBefore = !this.onBefore ? 0
                : Math.max(1, Math.min(STEPS, (this.widthBefore + SkyFadeConfig.STEP_BLOCKS / 2) / SkyFadeConfig.STEP_BLOCKS));
        this.blendBefore = this.blend = SkyFadeConfig.thickFogBlend();
        this.cloudBefore = this.cloudMode = SkyFadeConfig.cloudsMode();
    }

    /** Adds the group's rows to the list. Called again whenever the screen is built anew. */
    public void add(OptionsList list, Font font) {
        this.rows.clear();
        this.thickFogButton = null;
        this.voxyButton = null;
        this.occlusionButton = null;
        this.displayedOcclusion = null;

        WidthSlider slider = new WidthSlider(FULL);
        slider.active = this.why == null;
        list.addSmall(List.<AbstractWidget>of(slider));
        if (this.why != null) return;

        List<AbstractWidget> halves = new ArrayList<>();
        List<AbstractWidget> dhPair = new ArrayList<>();
        // the thick fog and cloud rows share a line only if both labels fit a column in this language
        boolean extras = !VANILLA_FOG && SkyFade.fullExtras();
        boolean narrow = fitsColumn(font, cloudName(), cloudValues())
                && (!extras || fitsColumn(font, blendName(), CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF));
        int width = narrow ? HALF : FULL;
        if (VANILLA_FOG) {
            // Minecraft 26.4: the game fades the terrain, covers the horizon and blends thick fog by itself.
            Button clouds = Button.builder(cloudLabel(), b -> {
                cycleClouds();
                b.setMessage(cloudLabel());
            }).width(width).tooltip(Tooltip.create(tr("tooltip.clouds_improved_fog", "With Improved Transparency on, the "
                    + "game already shows the clouds in the fade, and this changes nothing."))).build();
            halves.add(clouds);
        } else {
            boolean sky = SkyFade.skyExtras();
            if (extras) {
                this.thickFogButton = Button.builder(blendLabel(), b -> {
                    this.blend = !this.blend;
                    b.setMessage(blendLabel());
                }).width(width).build();
                halves.add(this.thickFogButton);
            }
            if (sky) {
                Button.Builder clouds = Button.builder(cloudLabel(), b -> {
                    cycleClouds();
                    b.setMessage(cloudLabel());
                }).width(width);
                if (CLOUD_PICTURE) {
                    clouds.tooltip(Tooltip.create(tr("tooltip.clouds_modes",
                            "Smooth: the clouds behind the fading terrain are mixed into the fade, as Minecraft 26.4 does. "
                                    + "It draws the game's clouds a second time, and uses the pattern while another mod "
                                    + "draws the clouds. Pattern: pixels of the terrain are left out so the clouds show "
                                    + "between them.")));
                }
                halves.add(clouds.build());
            }
            if (extras && DISTANT_HORIZONS) {
                // always a row of their own: the switch and, beside it, how thick the fog may get
                dhPair.add(Button.builder(dhLabel(), b -> {
                    SkyFadeConfig.setDhBiomeFog(!SkyFadeConfig.dhBiomeFogSet());
                    b.setMessage(dhLabel());
                }).width(HALF).build());
                dhPair.add(new DhMaxSlider(HALF));
            }
        }
        this.rows.addAll(halves);
        if (narrow) {
            if (!halves.isEmpty()) list.addSmall(List.copyOf(halves));
        } else {
            for (AbstractWidget wide : halves) list.addSmall(List.<AbstractWidget>of(wide));
        }
        if (!dhPair.isEmpty()) {
            this.rows.addAll(dhPair);
            list.addSmall(List.copyOf(dhPair));
        }

        this.occlusionButton = Button.builder(Component.empty(), b -> {
            SkyFadeConfig.setSodiumFogOcclusionOff(!SkyFadeConfig.sodiumFogOcclusionOffSet());
            updateOcclusion();
        }).width(FULL).build();
        full(list, this.occlusionButton);
        if (extras) {
            this.voxyButton = Button.builder(voxyLabel(), b -> {
                SkyFadeConfig.setVoxyKeepTerrain(!SkyFadeConfig.voxyKeepTerrainSet());
                b.setMessage(voxyLabel());
            }).width(FULL).build();
            if (ATMOSPHERICS) {
                this.voxyButton.setTooltip(Tooltip.create(tr("tooltip.voxy_atmospherics",
                        "With Atmospherics installed, Voxy's distant terrain is left to Atmospherics.")));
            }
            full(list, this.voxyButton);
        }
        if (VOXY) {
            full(list, Button.builder(pauseLabel(), b -> {
                SkyFadeConfig.setVoxyPause((SkyFadeConfig.voxyPause() + 1) % 3);
                SkyFade.invalidatePause();
                b.setMessage(pauseLabel());
                updateOcclusion();
            }).width(FULL).tooltip(Tooltip.create(
                    tr("tooltip.voxy_pause", "Voxy's distant terrain continues behind the edge of the normal terrain, so "
                            + "there is no sky there to fade into. Paused while Voxy draws: the fade follows Voxy's own "
                            + "rendering switch. Always or never: for a Voxy version Presentation Tweaks cannot read that "
                            + "switch from."))).build());
        }
        refresh();
    }

    private void full(OptionsList list, AbstractWidget widget) {
        this.rows.add(widget);
        list.addSmall(List.<AbstractWidget>of(widget));
    }

    /** Greys the rows out while the slider is at Off, and those that cannot do anything right now. */
    private void refresh() {
        boolean on = this.steps > 0;
        for (AbstractWidget row : this.rows) row.active = on;
        // the thick fog blend only works with the horizon cover, which has no button (on unless the file says no)
        if (this.thickFogButton != null) this.thickFogButton.active = on && SkyFadeConfig.horizonCover();
        if (this.voxyButton != null && ATMOSPHERICS) this.voxyButton.active = false;
        this.displayedOcclusion = null;
        updateOcclusion();
    }

    /** Once a tick while the screen is open: what the fog occlusion row shows can change by itself (Voxy). */
    public void tick() {
        updateOcclusion();
    }

    /**
     * Writes the slider's value: the switch, and the width if the slider was moved to another step and is not at Off
     * (otherwise the width stays what it was, also one set in the file that is none of the slider's four: opening
     * and closing the screen changes nothing). Notes whether the resources have to be loaded again. Does nothing
     * the second time.
     */
    public void apply() {
        if (this.why != null) return;
        boolean on = this.steps > 0;
        if (on != this.onBefore) {
            Tweaks.setSkyFadeOnly(on);
            // 26.4: what the sky fade adds to Sodium's terrain shader is written into it when the resources are loaded
            if (VANILLA_FOG) reloadPending = true;
        }
        int width = on && this.steps != this.stepsBefore ? this.steps * SkyFadeConfig.STEP_BLOCKS : this.widthBefore;
        if (width != this.widthBefore) {
            SkyFadeConfig.setFadeWidth(width);
            // 26.4: the width goes into the fog data of each frame and counts at once
            if (!VANILLA_FOG) reloadPending = true;
        }
        if (this.blend != this.blendBefore) {
            SkyFadeConfig.setThickFogBlend(this.blend);
            reloadPending = true;
        }
        if (this.cloudMode != this.cloudBefore) {
            SkyFadeConfig.setCloudsMode(this.cloudMode);
            reloadPending = true;
        }
        remember();
    }

    /** True while a change that {@link #apply} wrote still waits for the resources to be loaded again. */
    public static boolean reloadPending() {
        return reloadPending;
    }

    /** Loads the resources again if {@link #apply} found that a change needs it, of this screen or of one before it. */
    public static void reloadIfNeeded() {
        if (!reloadPending) return;
        reloadPending = false;
        Minecraft.getInstance().reloadResourcePacks();
    }

    /**
     * A text from the language files (assets/presentation-tweaks/lang), with the English text as fallback, so the
     * rows also read right when the mod's language files are not loaded (no Fabric resource loader).
     */
    private static MutableComponent tr(String key, String english, Object... args) {
        return Component.translatableWithFallback("presentation-tweaks.sky_fade." + key, english, args);
    }

    private static Component sliderLabel(int steps) {
        Component name = Component.translatableWithFallback("presentation-tweaks.option.sky_fade", "Horizon fade");
        // Two texts for the same English words: Polish, Russian and Ukrainian use another form of "blocks" after 24
        // and 32 than after 8 and 16.
        return CommonComponents.optionNameValue(name, steps == 0 ? CommonComponents.OPTION_OFF
                : tr(steps >= 3 ? "value.blocks_few" : "value.blocks", "%s blocks", steps * SkyFadeConfig.STEP_BLOCKS));
    }

    private Component sliderTooltip() {
        // Minecraft 26.4 fades the terrain by itself (Improved Fog), so the sky fade does something else there
        MutableComponent text = Component.translatable("presentation-tweaks.option.sky_fade"
                + (VANILLA_FOG ? ".tooltip_improved_fog" : ".tooltip"));
        text = text.append("\n\n").append(Component.translatableWithFallback("presentation-tweaks.option.sky_fade.width_hint",
                "The number is how many blocks before the edge the fade starts. A change is used when you close this screen."));
        if (this.why != null) text = text.append("\n\n").append(this.why);
        return text;
    }

    /** Whether the terrain fade pauses with Voxy; saved and counting at once (within half a second). */
    private static Component pauseLabel() {
        int mode = SkyFadeConfig.voxyPause();
        return CommonComponents.optionNameValue(tr("option.voxy_pause", "Terrain fade with Voxy"),
                mode == SkyFadeConfig.VOXY_PAUSE_ALWAYS ? tr("value.voxy_pause_always", "Always paused")
                        : mode == SkyFadeConfig.VOXY_PAUSE_NEVER ? tr("value.voxy_pause_never", "Never paused")
                        : tr("value.voxy_pause_auto", "Paused while Voxy draws"));
    }

    /** Whether a label fits a column's button with each of the given values (2 px free on each side, and 2 more). */
    private static boolean fitsColumn(Font font, Component name, Component... values) {
        for (Component value : values) {
            if (font.width(CommonComponents.optionNameValue(name, value)) > HALF - 6) return false;
        }
        return true;
    }

    private static Component blendName() {
        return tr("option.thick_fog_blend", "Thick fog fades too");
    }

    /** The last tenth of thick normal fog fades into the sky as well; only with the horizon cover. */
    private Component blendLabel() {
        return CommonComponents.optionStatus(blendName(), this.blend);
    }

    private static Component cloudName() {
        return tr("option.clouds_through_fade", "Clouds show through");
    }

    private static Component[] cloudValues() {
        return CLOUD_PICTURE
                ? new Component[] {CommonComponents.OPTION_OFF, tr("value.clouds_smooth", "Smooth"), tr("value.clouds_pattern", "Pattern")}
                : new Component[] {CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF};
    }

    private void cycleClouds() {
        if (CLOUD_PICTURE) {
            // smooth -> pattern -> off -> smooth
            this.cloudMode = (this.cloudMode + 2) % 3;
        } else if (this.cloudMode != SkyFadeConfig.CLOUDS_OFF) {
            this.cloudMode = SkyFadeConfig.CLOUDS_OFF;
        } else {
            // On/off screens can share a settings file with a version that supports Smooth.
            this.cloudMode = this.cloudBefore == SkyFadeConfig.CLOUDS_OFF ? SkyFadeConfig.CLOUDS_PATTERN : this.cloudBefore;
        }
    }

    private Component cloudLabel() {
        Component name = cloudName();
        if (CLOUD_PICTURE) {
            int mode = this.cloudMode;
            return CommonComponents.optionNameValue(name,
                    mode == SkyFadeConfig.CLOUDS_SMOOTH ? tr("value.clouds_smooth", "Smooth")
                            : mode == SkyFadeConfig.CLOUDS_PATTERN ? tr("value.clouds_pattern", "Pattern")
                            : CommonComponents.OPTION_OFF);
        }
        return CommonComponents.optionStatus(name, this.cloudMode != SkyFadeConfig.CLOUDS_OFF);
    }

    /** Shown only with Distant Horizons: biome fog on the real terrain and on its distant terrain. */
    private static Component dhLabel() {
        return CommonComponents.optionStatus(tr("option.dh_biome_fog", "Biome fog with DH"), SkyFadeConfig.dhBiomeFogSet());
    }

    private static Component dhMaxLabel(int steps) {
        return CommonComponents.optionNameValue(tr("option.dh_biome_fog_max", "At most"),
                Component.literal((steps * 100 / DH_MAX_STEPS) + "%"));
    }

    /** Voxy keeps drawing its distant terrain when the fog ends inside the render distance. */
    private static Component voxyLabel() {
        Component name = tr("option.voxy_terrain", "Voxy terrain in close fog");
        if (ATMOSPHERICS) return CommonComponents.optionNameValue(name, Component.literal("Atmospherics"));
        return CommonComponents.optionNameValue(name,
                SkyFadeConfig.voxyKeepTerrainSet() ? tr("value.shown", "Shown") : tr("value.voxy_decides", "Voxy decides"));
    }

    /** What the fog occlusion row shows, with the fade on or off as the slider stands (it is used when the screen closes). */
    private Occlusion occlusionState() {
        if (SkyFade.voxyNeedsChunks()) return Occlusion.VOXY;
        if (!SkyFade.activeWith(this.steps > 0)) return Occlusion.PAUSED;
        return SkyFadeConfig.sodiumFogOcclusionOffSet() ? Occlusion.KEPT_OFF : Occlusion.UNCHANGED;
    }

    private void updateOcclusion() {
        if (this.occlusionButton == null) return;
        Occlusion state = occlusionState();
        if (state == this.displayedOcclusion) return;
        this.displayedOcclusion = state;
        boolean off = state == Occlusion.VOXY || state == Occlusion.KEPT_OFF;
        this.occlusionButton.setMessage(CommonComponents.optionNameValue(tr("option.sodium_fog_occlusion", "Sodium fog occlusion"),
                off ? tr("value.kept_off", "Kept off") : tr("value.not_touched", "Not touched")));
        this.occlusionButton.active = this.steps > 0 && (state == Occlusion.KEPT_OFF || state == Occlusion.UNCHANGED);
        this.occlusionButton.setTooltip(switch (state) {
            case VOXY -> Tooltip.create(tr("tooltip.occlusion_voxy",
                    "Fog occlusion stays off while Voxy draws distant terrain so that no gaps appear in the fog."));
            case PAUSED -> Tooltip.create(tr("tooltip.occlusion_paused",
                    "While the terrain fade is paused, this setting has no effect."));
            default -> null;
        });
    }

    /** Saved when the slider is let go of or moved; counts at once. */
    private static class DhMaxSlider extends AbstractSliderButton {
        private int steps;

        DhMaxSlider(int width) {
            super(0, 0, width, 20, dhMaxLabel(Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS)),
                    Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS) / (double) DH_MAX_STEPS);
            this.steps = Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS);
        }

        @Override
        protected void updateMessage() {
            setMessage(dhMaxLabel(this.steps));
        }

        @Override
        protected void applyValue() {
            int now = (int) Math.round(this.value * DH_MAX_STEPS);
            if (now != this.steps) {
                this.steps = now;
                SkyFadeConfig.setDhBiomeFogMax(this.steps / (float) DH_MAX_STEPS);
            }
        }
    }

    /** Off, then 8 to 32 blocks. Used when the screen closes ({@link HorizonFadeRows#apply}). */
    private class WidthSlider extends AbstractSliderButton {
        WidthSlider(int width) {
            super(0, 0, width, 20, sliderLabel(HorizonFadeRows.this.steps), HorizonFadeRows.this.steps / (double) STEPS);
            setTooltip(Tooltip.create(sliderTooltip()));
        }

        @Override
        protected void updateMessage() {
            setMessage(sliderLabel(HorizonFadeRows.this.steps));
        }

        @Override
        protected void applyValue() {
            int now = (int) Math.round(this.value * STEPS);
            if (now == HorizonFadeRows.this.steps) return;
            HorizonFadeRows.this.steps = now;
            refresh();
        }
    }
}
