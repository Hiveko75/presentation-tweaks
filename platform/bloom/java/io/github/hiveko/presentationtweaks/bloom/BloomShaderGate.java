package io.github.hiveko.presentationtweaks.bloom;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Bloom: whether the game's item and particle shaders, as they are in use right now, carry the bloom's code.
 *
 * <p>The code is added where the game hands out a shader's source, and that is asked of one set of loaded shaders
 * at a time. A reload reads a new set while the old one is still in use, and a reload that fails leaves the old set
 * in use. So each result is kept with the set it was read from, and only the results of the set the game has
 * really taken into use count. A stage that was not read, or whose source is missing, counts as not carrying the
 * code.</p>
 *
 * <p>Taking a set into use has two steps here, because the game's own method can still fail between them: the set
 * a reload is about to install is only remembered ({@link #candidate}), and it counts once that method has
 * returned normally ({@link #installed}), which is after the game has swapped its pipeline cache.</p>
 *
 * <p>The answers are published as one value, so a reader on another thread never sees the stages of two sets
 * mixed. Sets are held weakly: one that a failed reload leaves behind is not kept alive from here.</p>
 */
public final class BloomShaderGate {
    public static final int ITEM_VERTEX = 0, PARTICLE_VERTEX = 1, PARTICLE_FRAGMENT = 2;

    /** One set of loaded shaders and the stages of it that took the bloom's code, as bits. */
    private static final class Entry {
        final WeakReference<Object> shaders;
        int stages;
        Entry(Object shaders) { this.shaders = new WeakReference<>(shaders); }
    }

    /** The set in use, any set still loading, and at most the leftovers of failed reloads until they are collected. */
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static WeakReference<Object> candidate = new WeakReference<>(null);
    private static WeakReference<Object> active = new WeakReference<>(null);
    /** The stages of the set in use, as bits. One write per change. */
    private static volatile int published = 0;

    private BloomShaderGate() {}

    /** Whether the item shader in use carries the "only in the dark" value. */
    public static boolean itemVertex() { return (published & 1 << ITEM_VERTEX) != 0; }

    /** Whether both stages of the particle shader in use carry the bloom's code. */
    public static boolean particles() {
        int both = 1 << PARTICLE_VERTEX | 1 << PARTICLE_FRAGMENT;
        return (published & both) == both;
    }

    private static Entry entry(Object shaders, boolean make) {
        Entry found = null;
        for (int i = ENTRIES.size() - 1; i >= 0; i--) {
            Object set = ENTRIES.get(i).shaders.get();
            if (set == null) ENTRIES.remove(i);
            else if (set == shaders) found = ENTRIES.get(i);
        }
        if (found == null && make) ENTRIES.add(found = new Entry(shaders));
        return found;
    }

    /** A stage's source was handed out by this set of shaders: whether the bloom's code could be added. */
    public static synchronized void result(Object shaders, int stage, boolean applied) {
        Entry entry = entry(shaders, true);
        entry.stages = applied ? entry.stages | 1 << stage : entry.stages & ~(1 << stage);
        if (shaders == active.get()) published = entry.stages;
    }

    /** A reload is about to install this set. It does not count yet. */
    public static synchronized void candidate(Object shaders) {
        candidate = new WeakReference<>(shaders);
    }

    /** The reload's install step has returned normally: the set it was about to install is in use now. */
    public static synchronized void installed() {
        Object shaders = candidate.get();
        if (shaders == null) return;
        active = new WeakReference<>(shaders);
        Entry entry = entry(shaders, false);
        published = entry == null ? 0 : entry.stages;
        ENTRIES.removeIf(other -> other != entry);
    }
}
