package io.github.hiveko.presentationtweaks.skyfade.compat;


import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiMutableFogRenderParam;
import io.github.hiveko.presentationtweaks.skyfade.SkyExtras;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;

/**
 * Distant Horizons: with "biome fog with Distant Horizons" on, its far terrain gets the game's normal fog distances
 * ({@link #biomeFog}), through Distant Horizons' own "before fog render" event.
 *
 * <p>Minecraft 1.21.1 has no fog of its own for biomes and rain; see {@link SkyExtras#terrainFog} for which fog it is here.
 */
public final class DhFog extends DhApiBeforeFogRenderEvent {
    private DhFog() {}

    /** Called once at start when Distant Horizons is installed. */
    public static void register() {
        DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhFog());
        SkyFade.LOGGER.info("Sky Fade: hooked Distant Horizons' fog (setting sky_fade_dh_biome_fog)");
    }

    @Override
    public void beforeRender(DhApiCancelableEventParam<DhApiBeforeFogRenderEvent.EventParam> event) {
        biomeFog(event);
    }

    /**
     * Biome fog on the distant terrain: Distant Horizons' far fog becomes a straight (linear) fog with the
     * game's normal fog distances, which Sky Fade also put back on the real terrain. Distant Horizons
     * measures its fog as a share of its own render distance, so blocks are divided by that.
     */
    private static void biomeFog(DhApiCancelableEventParam<DhApiBeforeFogRenderEvent.EventParam> event) {
        float[] fog = SkyExtras.dhBiomeFog();
        if (fog == null) return;
        Integer chunks = DhApi.Delayed.configs == null ? null : DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
        if (chunks == null || chunks <= 0) return;
        float blocks = chunks * 16f;
        DhApiMutableFogRenderParam far = event.value.getFogRenderParam();
        far.setFarFogFalloff(EDhApiFogFalloff.LINEAR);
        far.setFarFogStartPercent(fog[0] / blocks);
        far.setFarFogEndPercent(fog[1] / blocks);
        far.setFarFogMinThickness(0f);
        far.setFarFogMaxThickness(SkyFadeConfig.dhBiomeFogMax());
    }
}
