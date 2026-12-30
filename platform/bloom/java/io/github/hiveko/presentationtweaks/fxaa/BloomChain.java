package io.github.hiveko.presentationtweaks.fxaa;

import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

/** The bloom's two post chains: their names, what each pass must read and write, and the values handed to them. */
final class BloomChain {
    static final Identifier CHAIN_ID = id("bloom_fxaa");
    static final Identifier EXTRACT_ID = id("bloom_extract"), NEAR_ID = id("bloom_near"), WIDE_ID = id("bloom_wide"),
            WIDER_ID = id("bloom_wider"), WIDEST_ID = id("bloom_widest");
    static final Identifier RESULT = id("fxaa_result");
    static final Identifier CLEAN_UP = id("bloom_cleanup");
    static final Set<Identifier> CLEAN_UP_TARGETS = Set.of(PostChain.MAIN_TARGET_ID, RESULT);
    static final Set<Identifier> TARGETS = Set.of(PostChain.MAIN_TARGET_ID, RESULT, EXTRACT_ID, NEAR_ID, WIDE_ID,
            WIDER_ID, WIDEST_ID);
    /** The value block of the bloom passes: six rows of four floats. */
    static final int CONFIG_BYTES = 6 * 4 * Float.BYTES;

    private BloomChain() {}

    static Identifier id(String path) { return Identifier.fromNamespaceAndPath("presentation-tweaks", path); }

    static void checkWrites(Map<Identifier, ResourceHandle<RenderTarget>> before,
                            Map<Identifier, ResourceHandle<RenderTarget>> handles) {
        for (var entry : before.entrySet()) {
            Identifier id = entry.getKey();
            boolean written = handles.get(id) != entry.getValue();
            if (id.equals(PostChain.MAIN_TARGET_ID) ? written : !written)
                throw new IllegalStateException("Unexpected bloom post chain: " + id
                        + (written ? " is written" : " is not written"));
        }
    }

    /** Check the pass contracts without a frame graph or any target allocation. */
    static List<PostPass> checkPasses(PostChain chain) {
        var passes = ((PostChainAccessor) chain).presentationTweaks$passes();
        validatePasses(passes.stream().map(PostPassAccessor.class::cast).toList());
        return passes;
    }

    static void validatePasses(List<PostPassAccessor> passes) {
        if (passes.size() != 7) throw new IllegalStateException("Unexpected bloom post chain: " + passes.size() + " passes");
        // every pass reads the settings block (the four blur passes since the test chains), so an old file for any
        // one of them, from a resource pack, is found here and not by a half-set block in the shader
        for (int index = 0; index < passes.size(); index++) {
            var block = passes.get(index).presentationTweaks$customUniforms().get("BloomConfig");
            if (block == null || block.size() < CONFIG_BYTES)
                throw new IllegalStateException("Unexpected bloom post chain: pass " + (index + 1) + " has no full BloomConfig");
        }
        // Every pass must read and write exactly what this code expects, in this order. That also rules out a pass
        // that samples the picture it writes, which the layout check below cannot see.
        Identifier[] writes = {EXTRACT_ID, NEAR_ID, WIDE_ID, WIDER_ID, WIDEST_ID, EXTRACT_ID, RESULT};
        List<Set<Identifier>> reads = List.of(Set.of(PostChain.MAIN_TARGET_ID), Set.of(EXTRACT_ID), Set.of(NEAR_ID), Set.of(WIDE_ID),
                Set.of(WIDER_ID), Set.of(NEAR_ID, WIDE_ID, WIDER_ID, WIDEST_ID), Set.of(PostChain.MAIN_TARGET_ID, EXTRACT_ID));
        for (int index = 0; index < writes.length; index++) {
            PostPassAccessor pass = passes.get(index);
            Set<Identifier> read = new HashSet<>();
            for (PostPass.Input input : pass.presentationTweaks$inputs()) {
                if (input instanceof PostPass.TargetInput target) read.add(target.targetId());
            }
            Identifier written = pass.presentationTweaks$outputTargetId();
            if (!writes[index].equals(written) || !read.equals(reads.get(index)))
                throw new IllegalStateException("Unexpected bloom post chain: pass " + (index + 1) + " reads " + read
                        + " and writes " + written);
        }
    }

    /** The clean-up chain: one pass that reads the main picture and nothing else, and writes the result. */
    static void checkCleanUp(PostChain chain) {
        var passes = ((PostChainAccessor) chain).presentationTweaks$passes();
        validateCleanUp(passes.stream().map(PostPassAccessor.class::cast).toList());
    }

    static void validateCleanUp(List<PostPassAccessor> passes) {
        if (passes.size() != 1) throw new IllegalStateException("Unexpected bloom clean-up chain: " + passes.size() + " passes");
        PostPassAccessor pass = passes.getFirst();
        Set<Identifier> read = new HashSet<>();
        for (PostPass.Input input : pass.presentationTweaks$inputs()) {
            if (input instanceof PostPass.TargetInput target) read.add(target.targetId());
        }
        if (!RESULT.equals(pass.presentationTweaks$outputTargetId()) || !read.equals(Set.of(PostChain.MAIN_TARGET_ID)))
            throw new IllegalStateException("Unexpected bloom clean-up chain: it reads " + read + " and writes "
                    + pass.presentationTweaks$outputTargetId());
    }
}
