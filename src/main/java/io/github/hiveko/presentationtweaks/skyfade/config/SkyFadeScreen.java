package io.github.hiveko.presentationtweaks.skyfade.config;

import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * The sky fade's settings screen (the button beside its switch on the Presentation Tweaks screen), made of Minecraft's own widgets: the fade
 * width slider and Done. When the width changed, Done saves it and reloads resources, so Sodium's terrain
 * shader is made again with the new width. In the jars that draw into the sky there are also two
 * buttons for the horizon cover and the haze ring, saved and counting at once, and one for the thick fog
 * blend, which is part of the terrain shader and so also needs the reload on Done. With Voxy installed there
 * is one more row: whether the terrain fade pauses with Voxy.
 */
public class SkyFadeScreen extends Screen {
    private static final int MAX_STEPS = SkyFadeConfig.MAX_BLOCKS / SkyFadeConfig.STEP_BLOCKS;
    private final Screen parent;
    private final int before;
    private final boolean blendBefore;
    private final int cloudBefore;
    /** Fade width in half chunks (8 blocks each); 0 = game default. */
    private int steps;
    private Button occlusionButton;
    private Occlusion displayedOcclusion;

    public SkyFadeScreen(Screen parent) {
        super(Component.translatable("presentation-tweaks.option.sky_fade"));
        this.parent = parent;
        this.before = SkyFadeConfig.fadeWidth();
        this.blendBefore = SkyFadeConfig.thickFogBlendActive();
        this.cloudBefore = SkyFadeConfig.cloudsMode();
        this.steps = Math.min(MAX_STEPS, (before + SkyFadeConfig.STEP_BLOCKS / 2) / SkyFadeConfig.STEP_BLOCKS);
    }

    /** Opens this screen; Done goes back to {@code parent}. */
    public static void open(Screen parent) {
        ScreenSwitch.open(new SkyFadeScreen(parent));
    }

    @Override
    protected void init() {
        int w = 310;
        int x = (this.width - w) / 2;
        int y = this.height / 6;
        addRenderableWidget(new StringWidget(x, y, w, 9, this.title, this.font));
        WidthSlider slider = addRenderableWidget(new WidthSlider(x, y + 20, w));
        Component widthHelp = VANILLA_FOG
                ? tr("fade_width.help_improved_fog",
                "How far before the edge of your render distance the terrain starts fading into the sky (with the game's "
                        + "Improved Fog on; without it, into the fog colour). Game default: a tenth of the render distance "
                        + "(4 to 64 blocks). Otherwise half a chunk to 4 chunks. A wider fade hides the edge more softly.")
                : tr("fade_width.help",
                "How far before the edge of your render distance the terrain starts fading into the sky. "
                        + "Game default: a tenth of the render distance (4 to 64 blocks). Otherwise half a chunk to 4 chunks. "
                        + "A wider fade hides the edge more softly. Done reloads the resources once to apply a change.");
        MultiLineTextWidget help = new MultiLineTextWidget(x, y + 48, widthHelp, this.font);
        help.setMaxWidth(w).setCentered(true);
        if (VANILLA_FOG) {
            // Minecraft 26.4: the game fades the terrain, covers the horizon and blends thick fog by itself.
            int by = this.height - 64;
            addRingButton(x, by, w);
            addRenderableWidget(Button.builder(cloudLabel(), b -> {
                SkyFadeConfig.setCloudsThroughFade(!SkyFadeConfig.cloudsThroughFade());
                b.setMessage(cloudLabel());
            }).bounds(x, by - 24, w, 20).build()).setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                    tr("tooltip.clouds_improved_fog", "With Improved Transparency on, the game already shows the clouds "
                            + "in the fade, and this changes nothing.")));
            addOcclusionButton(x, by - 48, w);
            if (VOXY) addPauseButton(x, by - 72, w);
            showWidthHelp(slider, help, widthHelp, by - (VOXY ? 72 : 48));
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                    .bounds((this.width - 200) / 2, this.height - 36, 200, 20).build());
            return;
        }
        // Rows from the bottom: horizon cover and haze ring (jars with SkyExtras), then the thick fog blend
        // (jars with DhFog), then Sodium fog occlusion (with Voxy in jars with DhFog), clouds through the fade
        // (jars with SkyExtras) and the DH row (jars with DhFog).
        boolean sky = io.github.hiveko.presentationtweaks.skyfade.SkyFade.skyExtras();
        boolean extras = io.github.hiveko.presentationtweaks.skyfade.SkyFade.fullExtras();
        if (sky) {
            int half = (w - 6) / 2;
            int by = this.height - 64;
            addRenderableWidget(Button.builder(coverLabel(), b -> {
                SkyFadeConfig.setHorizonCover(!SkyFadeConfig.horizonCover());
                b.setMessage(coverLabel());
            }).bounds(x, by, half, 20).build());
            addRingButton(x + half + 6, by, half);
            if (extras) {
                addRenderableWidget(Button.builder(blendLabel(), b -> {
                    SkyFadeConfig.setThickFogBlend(!SkyFadeConfig.thickFogBlend());
                    b.setMessage(blendLabel());
                }).bounds(x, by - 24, w, 20).build());
            }
        }
        int oy = extras ? this.height - 112 : sky ? this.height - 88 : this.height - 64;
        if (extras && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("distanthorizons")) {
            addRenderableWidget(Button.builder(dhLabel(), b -> {
                SkyFadeConfig.setDhBiomeFog(!SkyFadeConfig.dhBiomeFog());
                b.setMessage(dhLabel());
            }).bounds(x, oy - 24, (w - 6) / 2, 20).build());
            addRenderableWidget(new DhMaxSlider(x + (w - 6) / 2 + 6, oy - 24, (w - 6) / 2));
        }
        boolean dhRow = extras && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("distanthorizons");
        // The highest row so far; the clouds row and, with Voxy installed, the Voxy pause row go above it.
        int top = oy - (dhRow ? 24 : 0);
        if (sky) {
            top -= 24;
            Button clouds = addRenderableWidget(Button.builder(cloudLabel(), b -> {
                if (CLOUD_PICTURE) {
                    // smooth -> pattern -> off -> smooth
                    SkyFadeConfig.setCloudsMode((SkyFadeConfig.cloudsMode() + 2) % 3);
                } else {
                    SkyFadeConfig.setCloudsThroughFade(!SkyFadeConfig.cloudsThroughFade());
                }
                b.setMessage(cloudLabel());
            }).bounds(x, top, w, 20).build());
            if (CLOUD_PICTURE) {
                clouds.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tr("tooltip.clouds_modes",
                        "Smooth: the clouds behind the fading terrain are mixed into the fade, as Minecraft 26.4 does. "
                                + "It draws the game's clouds a second time, and uses the pattern while another mod "
                                + "draws the clouds. Pattern: pixels of the terrain are left out so the clouds show "
                                + "between them.")));
            }
        }
        if (VOXY) {
            top -= 24;
            addPauseButton(x, top, w);
        }
        showWidthHelp(slider, help, widthHelp, top);
        int ow = extras ? (w - 6) / 2 : w;
        addOcclusionButton(x, oy, ow);
        if (extras) {
            Button voxyButton = addRenderableWidget(Button.builder(voxyLabel(), b -> {
                SkyFadeConfig.setVoxyKeepTerrain(!SkyFadeConfig.voxyKeepTerrain());
                b.setMessage(voxyLabel());
            }).bounds(x + ow + 6, oy, ow, 20).build());
            if (ATMOSPHERICS) {
                voxyButton.active = false;
                voxyButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tr("tooltip.voxy_atmospherics",
                        "With Atmospherics installed, Voxy's distant terrain is left to Atmospherics.")));
            }
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds((this.width - 200) / 2, this.height - 36, 200, 20).build());
    }

    private void showWidthHelp(WidthSlider slider, MultiLineTextWidget help, Component text, int firstRow) {
        if (help.getY() + help.getHeight() + 4 <= firstRow) addRenderableWidget(help);
        else slider.setTooltip(Tooltip.create(text));
    }

    private void addPauseButton(int x, int y, int width) {
        addRenderableWidget(Button.builder(pauseLabel(), b -> {
            SkyFadeConfig.setVoxyPause((SkyFadeConfig.voxyPause() + 1) % 3);
            SkyFade.invalidatePause();
            b.setMessage(pauseLabel());
            updateOcclusion();
        }).bounds(x, y, width, 20).build()).setTooltip(Tooltip.create(
                tr("tooltip.voxy_pause", "Voxy's distant terrain continues behind the edge of the normal terrain, so "
                        + "there is no sky there to fade into. Paused while Voxy draws: the fade follows Voxy's own "
                        + "rendering switch. Always or never: for a Voxy version Presentation Tweaks cannot read that switch from.")));
    }

    @Override
    public void onClose() {
        int after = steps * SkyFadeConfig.STEP_BLOCKS;
        Minecraft mc = Minecraft.getInstance();
        ScreenSwitch.open(parent);
        boolean reload = SkyFadeConfig.thickFogBlendActive() != blendBefore || SkyFadeConfig.cloudsMode() != cloudBefore;
        if (after != before) {
            SkyFadeConfig.setFadeWidth(after);
            // 26.4: the width goes into the fog data of each frame and counts at once
            if (!VANILLA_FOG) reload = true;
        }
        if (reload) mc.reloadResourcePacks();
    }

    /**
     * A text from the language files (assets/presentation-tweaks/lang), with the English text as fallback, so the screen
     * also reads right when the mod's language files are not loaded (no Fabric resource loader).
     */
    private static Component tr(String key, String english, Object... args) {
        return Component.translatableWithFallback("presentation-tweaks.sky_fade." + key, english, args);
    }

    /** Hides sun, moon and stars below the horizon. */
    private static Component coverLabel() {
        return CommonComponents.optionStatus(tr("option.horizon_cover", "Horizon cover"), SkyFadeConfig.horizonCover());
    }

    /** Minecraft 26.4: Sky Fade as an add-on to the game's Improved Fog. */
    private static final boolean VANILLA_FOG = io.github.hiveko.presentationtweaks.skyfade.SkyFade.vanillaFog();

    /** The Voxy hook is omitted when Atmospherics is installed. The haze ring follows its live master switch. */
    private static final boolean ATMOSPHERICS = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("atmospherics");

    /** Jars that can mix the clouds into the fade (26.3): the clouds row has three values there. */
    private static final boolean CLOUD_PICTURE = io.github.hiveko.presentationtweaks.skyfade.SkyFade.cloudPicture();

    /** The Voxy pause row is only shown with Voxy installed. */
    private static final boolean VOXY = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voxy");

    /** Whether the terrain fade pauses with Voxy; saved and counting at once (within half a second). */
    private static Component pauseLabel() {
        int mode = SkyFadeConfig.voxyPause();
        return CommonComponents.optionNameValue(tr("option.voxy_pause", "Terrain fade with Voxy"),
                mode == SkyFadeConfig.VOXY_PAUSE_ALWAYS ? tr("value.voxy_pause_always", "Always paused")
                        : mode == SkyFadeConfig.VOXY_PAUSE_NEVER ? tr("value.voxy_pause_never", "Never paused")
                        : tr("value.voxy_pause_auto", "Paused while Voxy draws"));
    }

    private void addRingButton(int x, int y, int width) {
        Button ring = addRenderableWidget(Button.builder(ringLabel(), b -> {
            SkyFadeConfig.setHazeRing(!SkyFadeConfig.hazeRing());
            b.setMessage(ringLabel());
        }).bounds(x, y, width, 20).build());
        if (SkyFade.atmospherics()) {
            ring.active = false;
            ring.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tr("tooltip.haze_ring_atmospherics",
                    "Atmospherics draws its own haze ring. The ring of Presentation Tweaks is used when Atmospherics is switched off.")));
        }
    }

    /** The haze band around the horizon, from resource packs. */
    private static Component ringLabel() {
        Component name = tr("option.haze_ring", "Haze ring");
        if (SkyFade.atmospherics()) return CommonComponents.optionNameValue(name, Component.literal("Atmospherics"));
        return CommonComponents.optionStatus(name, SkyFadeConfig.hazeRing());
    }

    /** The last tenth of thick normal fog fades into the sky; only with the horizon cover. */
    private static Component blendLabel() {
        Component name = tr("option.thick_fog_blend", "Thick fog fades into the sky");
        if (SkyFadeConfig.thickFogBlend() && !SkyFadeConfig.horizonCover()) {
            return CommonComponents.optionNameValue(name, tr("value.on_needs_cover", "ON (needs Horizon cover)"));
        }
        return CommonComponents.optionStatus(name, SkyFadeConfig.thickFogBlend());
    }

    /** Clouds behind the fading terrain show through it; part of the terrain shader, so Done reloads the resources. */
    private static Component cloudLabel() {
        Component name = tr("option.clouds_through_fade", "Clouds show through the fade");
        if (CLOUD_PICTURE) {
            int mode = SkyFadeConfig.cloudsMode();
            return CommonComponents.optionNameValue(name,
                    mode == SkyFadeConfig.CLOUDS_SMOOTH ? tr("value.clouds_smooth", "Smooth")
                            : mode == SkyFadeConfig.CLOUDS_PATTERN ? tr("value.clouds_pattern", "Pattern")
                            : CommonComponents.OPTION_OFF);
        }
        return CommonComponents.optionStatus(name, SkyFadeConfig.cloudsThroughFade());
    }

    /** Shown only with Distant Horizons: biome fog on the real terrain and on its distant terrain. */
    private static Component dhLabel() {
        return CommonComponents.optionStatus(tr("option.dh_biome_fog", "Biome fog with DH"), SkyFadeConfig.dhBiomeFog());
    }

    private enum Occlusion { VOXY, PAUSED, KEPT_OFF, UNCHANGED }

    private void addOcclusionButton(int x, int y, int width) {
        occlusionButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            SkyFadeConfig.setSodiumFogOcclusionOff(!SkyFadeConfig.sodiumFogOcclusionOff());
            updateOcclusion();
        }).bounds(x, y, width, 20).build());
        displayedOcclusion = null;
        updateOcclusion();
    }

    @Override
    public void tick() {
        super.tick();
        updateOcclusion();
    }

    private static Occlusion occlusionState() {
        if (SkyFade.voxyNeedsChunks()) return Occlusion.VOXY;
        if (!SkyFade.active()) return Occlusion.PAUSED;
        return SkyFade.suppressFogOcclusion() ? Occlusion.KEPT_OFF : Occlusion.UNCHANGED;
    }

    private void updateOcclusion() {
        if (occlusionButton == null) return;
        Occlusion state = occlusionState();
        if (state == displayedOcclusion) return;
        displayedOcclusion = state;
        boolean off = state == Occlusion.VOXY || state == Occlusion.KEPT_OFF;
        occlusionButton.setMessage(CommonComponents.optionNameValue(tr("option.sodium_fog_occlusion", "Sodium fog occlusion"),
                off ? tr("value.kept_off", "Kept off") : tr("value.not_touched", "Not touched")));
        occlusionButton.active = state == Occlusion.KEPT_OFF || state == Occlusion.UNCHANGED;
        occlusionButton.setTooltip(switch (state) {
            case VOXY -> Tooltip.create(tr("tooltip.occlusion_voxy",
                    "Fog occlusion stays off while Voxy draws distant terrain so that no gaps appear in the fog."));
            case PAUSED -> Tooltip.create(tr("tooltip.occlusion_paused",
                    "While the terrain fade is paused, this setting has no effect."));
            default -> null;
        });
    }

    /** Voxy keeps drawing its distant terrain when the fog ends inside the render distance. */
    private static Component voxyLabel() {
        Component name = tr("option.voxy_terrain", "Voxy terrain in close fog");
        if (ATMOSPHERICS) return CommonComponents.optionNameValue(name, Component.literal("Atmospherics"));
        return CommonComponents.optionNameValue(name,
                SkyFadeConfig.voxyKeepTerrain() ? tr("value.shown", "Shown") : tr("value.voxy_decides", "Voxy decides"));
    }

    private static Component label(int steps) {
        Component name = tr("option.fade_width", "Fade width");
        if (steps == 0) return CommonComponents.optionNameValue(name, tr("value.game_default", "Game default"));
        int blocks = steps * SkyFadeConfig.STEP_BLOCKS;
        String chunks = steps % 2 == 0 ? String.valueOf(steps / 2) : (steps / 2) + ".5";
        return CommonComponents.optionNameValue(name, steps == 2
                ? tr("value.chunk", "%s chunk (%s blocks)", chunks, blocks)
                : tr("value.chunks", "%s chunks (%s blocks)", chunks, blocks));
    }

    /** In 5 % steps: the thickest the biome fog may get on Distant Horizons' terrain. */
    private static final int DH_MAX_STEPS = 20;

    private static Component dhMaxLabel(int steps) {
        return CommonComponents.optionNameValue(tr("option.dh_biome_fog_max", "Thickest on distant terrain"),
                Component.literal((steps * 100 / DH_MAX_STEPS) + "%"));
    }

    /** Saved when the slider is let go of or moved; counts at once. */
    private static class DhMaxSlider extends AbstractSliderButton {
        private int steps;

        DhMaxSlider(int x, int y, int w) {
            super(x, y, w, 20, dhMaxLabel(Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS)),
                    Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS) / (double) DH_MAX_STEPS);
            this.steps = Math.round(SkyFadeConfig.dhBiomeFogMax() * DH_MAX_STEPS);
        }

        @Override
        protected void updateMessage() {
            setMessage(dhMaxLabel(steps));
        }

        @Override
        protected void applyValue() {
            int now = (int) Math.round(this.value * DH_MAX_STEPS);
            if (now != steps) {
                steps = now;
                SkyFadeConfig.setDhBiomeFogMax(steps / (float) DH_MAX_STEPS);
            }
        }
    }

    private class WidthSlider extends AbstractSliderButton {
        WidthSlider(int x, int y, int w) {
            super(x, y, w, 20, label(steps), steps / (double) MAX_STEPS);
        }

        @Override
        protected void updateMessage() {
            setMessage(label(steps));
        }

        @Override
        protected void applyValue() {
            steps = (int) Math.round(this.value * MAX_STEPS);
        }
    }
}
