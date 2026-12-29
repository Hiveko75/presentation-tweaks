package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

final class UniformUsage {
    static final int UNIFORM = GpuBuffer.USAGE_UNIFORM;
    static final int COPY_DST = GpuBuffer.USAGE_COPY_DST;

    private UniformUsage() {}
}
