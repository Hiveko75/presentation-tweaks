package io.github.hiveko.presentationtweaks.msaa;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which of the MSAA hooks really went into the game. Multisampling only works with all of them: a multisampled
 * picture drawn with pipelines or render passes that still expect one sample is an error in Vulkan. So the scene is
 * only switched over once every hook has reported in, and the names of missing ones are logged.
 */
public final class MsaaHooks {
    /** Simple class names of the mixins in {@code mixin.msaa}, all of which are needed. */
    public static final List<String> NEEDED = List.of(
            "VulkanGpuTextureMixin", "VulkanRenderPipelineMixin", "RenderPassCacheMixin",
            "FrontendCommandEncoderMixin", "FrontendRenderPassMixin", "PipelineBuilderMixin",
            "RenderPipelineInvoker", "FrontendGpuDeviceAccessor", "MsaaRenderTargetMixin", "MsaaGameRendererMixin");

    private static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();

    private MsaaHooks() {}

    /** Called by the mixin plugin after a mixin of {@code mixin.msaa} was applied. */
    public static void applied(String mixinClassName) {
        APPLIED.add(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
    }

    public static boolean complete() {
        return APPLIED.containsAll(NEEDED);
    }

    public static List<String> missing() {
        return NEEDED.stream().filter(name -> !APPLIED.contains(name)).toList();
    }
}
