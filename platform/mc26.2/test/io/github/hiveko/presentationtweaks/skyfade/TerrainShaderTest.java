package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.shaders.ShaderType;
import io.github.hiveko.presentationtweaks.skyfade.mixin.ShaderManagerMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class TerrainShaderTest {
    @Test
    void patchesOnlySodiumOpaqueFragments() throws Throwable {
        var owner = ShaderManagerMixin.class;
        var patch = MethodHandles.privateLookupIn(owner, MethodHandles.lookup())
                .findVirtual(owner, "skyFade$patchTerrainShader", MethodType.methodType(String.class, String.class,
                        Identifier.class, ShaderType.class)).bindTo(new ShaderManagerMixin() {});
        var id = Identifier.parse("sodium:blocks/block_layer_opaque");
        var fragment = ShaderType.FRAGMENT;
        try (var source = mockStatic(ShaderPatch.class, call -> "patched")) {
            assertNull(patch.invoke(null, id, fragment));
            assertEquals("base", patch.invoke("base", id, ShaderType.VERTEX));
            assertEquals("base", patch.invoke("base", Identifier.parse("test:block_layer_opaque"), fragment));
            assertEquals("base", patch.invoke("base", Identifier.parse("sodium:block_layer_translucent"), fragment));
            assertEquals("patched", patch.invoke("base", id, fragment));
        }
    }
}
