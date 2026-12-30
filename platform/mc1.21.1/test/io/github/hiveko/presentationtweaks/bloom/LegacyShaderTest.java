package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL20;
import org.junit.jupiter.api.Test;

class LegacyShaderTest {

    private static final String VERTEX = """
            #version 150
            uniform sampler2D Sampler2;
            out vec4 vertexColor;
            out vec4 lightMapColor;
            void main() {
                lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
                vertexColor = vec4(1);
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            in float vertexDistance;
            in vec4 vertexColor;
            void main() { fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor); }
            """;

    private final PackResources pack = mock(PackResources.class);
    private String config = """
            {"vertex":"v","fragment":"f","samplers":[{"name":"Sampler2"},{"name":"Unused"}]}
            """;

    private Resource resource(ResourceLocation id) {
        return new Resource(pack, () -> {
            String path = id.getPath();
            if (id.getNamespace().equals("presentation-tweaks"))
                return Files.newInputStream(Path.of("platform/blaze3d/resources/assets/presentation-tweaks", path));
            String source = path.endsWith(".json") ? config : path.endsWith(".vsh") ? VERTEX : FRAGMENT;
            return new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8));
        });
    }

    @Test
    void linksOnlyOncePerShaderAndRejectsBrokenPacks() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var game = mock(Minecraft.class);
        var resources = mock(ResourceManager.class);
        when(game.getResourceManager()).thenReturn(resources);
        when(resources.getResourceOrThrow(any())).thenAnswer(call -> resource(call.getArgument(0)));
        try (var client = mockStatic(Minecraft.class);
             var gl = mockStatic(GL20.class);
             var shaders = mockConstruction(ShaderInstance.class, (shader, call) -> {
                 ResourceProvider files = (ResourceProvider) call.arguments().getFirst();
                 String path = "shaders/core/" + call.arguments().get(1);
                 for (String extension : List.of(".json", ".vsh", ".fsh")) {
                     var entry = files.getResource(ResourceLocation.withDefaultNamespace(path + extension));
                     try (var stream = entry.orElseThrow().open()) {
                         String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                         assertFalse(text.isBlank());
                         assertFalse(text.contains("Unused"));
                     }
                 }
                 assertTrue(files.getResource(ResourceLocation.withDefaultNamespace("missing")).isEmpty());
             })) {
            client.when(Minecraft::getInstance).thenReturn(game);
            gl.when(() -> GL20.glGetProgrami(0, GL20.GL_LINK_STATUS)).thenReturn(1);
            var screen = BloomShaders.screen("bloom_blur", List.of("InSampler"), Map.of("Radius", 1));
            assertSame(screen, BloomShaders.screen("bloom_blur", List.of(), Map.of()));
            var item = BloomShaders.mark("item", "bloom_item_mark", "PT_BLOOM_DARK");
            assertSame(item, BloomShaders.mark("item", "bloom_item_mark"));
            assertNotNull(BloomShaders.sky("sun", "PT_SUN"));
            var particle = BloomShaders.particle("particle", "PT_BLOOM_PARTICLE");
            assertSame(particle, BloomShaders.particle("particle"));
            assertEquals(4, shaders.constructed().size());
            BloomShaders.close();
            for (var shader : shaders.constructed()) verify(shader).close();
            gl.when(() -> GL20.glGetProgrami(0, GL20.GL_LINK_STATUS)).thenReturn(0);
            assertThrows(IOException.class, () -> BloomShaders.sky("sun"));
            verify(shaders.constructed().getLast()).close();
            config = "{}";
            assertThrows(IOException.class, () -> BloomShaders.particle("particle"));
            config = "{";
            assertThrows(IOException.class, () -> BloomShaders.sky("sun"));
        } finally {
            BloomShaders.close();
        }
    }
}
