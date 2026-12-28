package io.github.hiveko.presentationtweaks.bloom;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Bloom: whether the game's item and particle shaders, as they are in use right now, carry the bloom's code.
 *
 * <p>The code is added where the game hands out a shader's source, and that is asked of one set of loaded shaders
 * at a time. A reload reads a new set while the old one is still in use, and a reload that fails leaves the old set
 * in use. So each result is kept with the set it was read from, and only the results of the set the game has taken
 * into use count. A stage that was not read, or whose source is missing, counts as not carrying the code. Both
 * stages of the particle shader are always judged from the same set.</p>
 */
public final class BloomShaderGate {
    public static final int ITEM_VERTEX = 0, PARTICLE_VERTEX = 1, PARTICLE_FRAGMENT = 2;

    /** Per set of loaded shaders, by identity: the three results. Holds the set in use and any set still loading. */
    private static final Map<Object, boolean[]> RESULTS = new IdentityHashMap<>();
    private static Object active;

    private BloomShaderGate() {}

    /** A stage's source was handed out by this set of shaders: whether the bloom's code could be added. */
    public static synchronized void result(Object shaders, int stage, boolean applied) {
        RESULTS.computeIfAbsent(shaders, key -> new boolean[3])[stage] = applied;
        if (shaders == active) publish();
    }

    /** The game has taken this set of shaders into use. Sets it has dropped, or never took, are forgotten. */
    public static synchronized void activated(Object shaders) {
        active = shaders;
        RESULTS.keySet().removeIf(key -> key != shaders);
        publish();
    }

    private static void publish() {
        boolean[] results = RESULTS.get(active);
        BloomItemGlow.patched(results != null && results[ITEM_VERTEX]);
        BloomParticles.patched(true, results != null && results[PARTICLE_VERTEX]);
        BloomParticles.patched(false, results != null && results[PARTICLE_FRAGMENT]);
    }
}
