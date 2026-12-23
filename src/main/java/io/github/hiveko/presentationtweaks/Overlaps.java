package io.github.hiveko.presentationtweaks;

import java.util.List;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/**
 * Mods that do the same as a tweak in a way that clashes when both run, so the tweak stays off while one of them is
 * installed (its mixins are left out by {@code MixinPlugin}, its switch is greyed out by {@code Tweaks.unavailable}).
 * <ul>
 *   <li>glowing trims: the other mods change the same light value. With two of them the later one wins, so a pulse
 *       or an "off" set in the other mod would be overruled by this switch.</li>
 *   <li>no floating fire: Tightfire gives the fire block its own offset function when the game registers its
 *       blocks; this mod would replace it, and with the switch off take it away.</li>
 *   <li>anti-aliasing: Salt's Anti Aliasing does the same on the same picture, and both would smooth it.</li>
 * </ul>
 * Mod ids were read from each mod's fabric.mod.json (20 Dec 2026): Glowing Trims by MinionDude19
 * ({@code glowing-trims}), Glowing Trims Mod by terex-mint ({@code glowing_trims}), Tightfire by AmyMialee
 * ({@code tightfire}) and Salt's Anti Aliasing ({@code salts_anti_aliasing}, the original 1.4 for 26.4 and Hiveko's
 * OpenGL build). The shown name is taken from
 * the installed mod itself.
 * <p>
 * Uses no game classes: {@code MixinPlugin} calls it before the mixins are applied. The same code as Convenience
 * Tweaks' list of clashing mods.
 */
public final class Overlaps {
    public static final String GLOWING_TRIMS = "glowing_trims";
    public static final String TIGHT_FIRE = "tight_fire";
    public static final String FXAA = "fxaa";
    public static final String SKY_FADE = "sky_fade";

    private static final Map<String, List<String>> MODS = Map.ofEntries(
            Map.entry(GLOWING_TRIMS, List.of("glowing-trims", "glowing_trims")),
            Map.entry(TIGHT_FIRE, List.of("tightfire")),
            Map.entry(FXAA, List.of("salts_anti_aliasing")),
            Map.entry(SKY_FADE, List.of("sky-fade")));

    private Overlaps() {}

    /** The mod id of an installed mod that clashes with this tweak, or null when there is none. */
    public static String installed(String tweak) {
        List<String> ids = MODS.get(tweak);
        if (ids == null) return null;
        FabricLoader loader = FabricLoader.getInstance();
        for (String entry : ids) {
            // "id@path": the mod counts only when it has that file (two mods with the same id)
            int at = entry.indexOf('@');
            String id = at < 0 ? entry : entry.substring(0, at);
            if (!loader.isModLoaded(id)) continue;
            if (at >= 0 && loader.getModContainer(id).flatMap(m -> m.findPath(entry.substring(at + 1))).isEmpty()) {
                continue;
            }
            return id;
        }
        return null;
    }

    /** The name of an installed mod that clashes with this tweak, as that mod gives it, or null when there is none. */
    public static String installedName(String tweak) {
        String id = installed(tweak);
        if (id == null) return null;
        return FabricLoader.getInstance().getModContainer(id)
                .map(ModContainer::getMetadata).map(m -> m.getName()).filter(n -> !n.isBlank()).orElse(id);
    }
}
