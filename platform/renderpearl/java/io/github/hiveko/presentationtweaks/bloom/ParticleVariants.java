package io.github.hiveko.presentationtweaks.bloom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Render thread only. AsyncParticles keeps references to the variants across shader reloads. */
final class ParticleVariants<T> {
    private final List<Map<T, T>> variants = new ArrayList<>();
    private final Set<T> checked = Collections.newSetFromMap(new IdentityHashMap<>());

    ParticleVariants(int formats) {
        for (int i = 0; i < 4 * formats; i++) variants.add(new IdentityHashMap<>());
    }

    static <T> T guard(T base, java.util.function.Function<Boolean, T> select) {
        if (base == null || !BloomParticles.on() || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return base;
        try {
            return select.apply(BloomDark.test());
        } catch (RuntimeException failure) {
            BloomParticles.failed(failure);
            return base;
        }
    }

    void reloaded() {
        checked.clear();
    }

    T select(T base, boolean glow, boolean dark, int format, Supplier<T> create, Consumer<T> compile) {
        var slot = variants.get(4 * format + (glow ? 2 : 0) + (dark ? 1 : 0));
        T variant = slot.get(base);
        if (variant == null) {
            variant = create.get();
            if (variant == null) return base;
            slot.put(base, variant);
        }
        if (!checked.contains(variant)) {
            compile.accept(variant);
            checked.add(variant);
        }
        return variant;
    }
}
