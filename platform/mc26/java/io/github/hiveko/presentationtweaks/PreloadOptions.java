package io.github.hiveko.presentationtweaks;

import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PreloadOptions {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks");

    private PreloadOptions() {}

    // Patches 1.1 cannot warm newer FXAA classes. Its public settings reader can still report
    // both opt-outs. Do not infer consent for other features or unknown Patches versions.
    private static boolean legacyFxaa(FabricLoader loader) throws ReflectiveOperationException {
        var patches = loader.getModContainer("modpack-patches")
                .or(() -> loader.getModContainer("vanilla-finest-fixes")).orElse(null);
        if (patches == null) return false;
        String version = patches.getMetadata().getVersion().getFriendlyString();
        String game = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        if (!("26.3".equals(game) && ("1.1.0+mc26.3".equals(version) || "1.1.0-players.2+mc26.3".equals(version)))
                && !("26.4.1".equals(game) && "1.1.0+mc26.4".equals(version))) return false;
        var get = Class.forName("io.github.hiveko.vanillafinest.fixes.FixesSettings")
                .getMethod("get", String.class, String.class);
        return Boolean.parseBoolean(((String) get.invoke(null, "performance.enabled", "true")).trim())
                && Boolean.parseBoolean(((String) get.invoke(null, "performance.fxaaPreload", "true")).trim());
    }

    /** Optional pack policy. The client also works without Modpack Patches. */
    @SuppressWarnings("unchecked")
    public static boolean allowed(String key) {
        try {
            var loader = FabricLoader.getInstance();
            if (loader.isModLoaded("vf_frame_trials")) return false;
            // Earlier Patches owns its switches but cannot report their values. Do not bypass an opt-out.
            boolean needsPolicy = loader.isModLoaded("modpack-patches") || loader.isModLoaded("vanilla-finest-fixes");
            for (var policy : loader.getEntrypointContainers("hiveko:preload_policy_v1", Predicate.class)) {
                if (!policy.getEntrypoint().test(key)) return false;
                String id = policy.getProvider().getMetadata().getId();
                if (id.equals("modpack-patches") || id.equals("vanilla-finest-fixes")) needsPolicy = false;
            }
            return !needsPolicy || ("fxaaPreload".equals(key) && legacyFxaa(loader));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            LOG.warn("Cannot check startup option {}", key, failure);
            return false;
        }
    }
}
