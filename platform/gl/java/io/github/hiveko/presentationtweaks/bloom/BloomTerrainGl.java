package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * Bloom: Sodium's terrain shader on the Minecraft versions where Sodium draws with its own OpenGL code (1.21.1, 1.21.11,
 * 26.1). There is one program for each kind of terrain layer, so the bloom's code is in it from the start and a uniform
 * switches it on, for each layer that is drawn. Without the supported set-up the shader is not touched at all.
 */
public final class BloomTerrainGl {
    private BloomTerrainGl() {}

    /** Sodium reads a shader file: its terrain shader's two stages get the bloom's code ({@link BloomTerrainSource}). */
    public static String patch(String source) {
        if (!BloomSettings.available()) return source;
        if (BloomTerrainSource.isVertex(source)) return BloomTerrainSource.switchedVertex(source);
        return BloomTerrainSource.isFragment(source) ? BloomTerrainSource.switchedFragment(source, source.contains("u_FogStart")
                ? BloomTerrainSource.ONE_FOG : BloomTerrainSource.TWO_FOGS) : source;
    }

    /** Sodium has set its program up for a terrain layer. A see-through layer writes no marks: its alpha is needed. */
    public static void begin(boolean seeThrough) {
        if (!BloomSettings.available()) return;
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int location = program == 0 ? -1 : GL20.glGetUniformLocation(program, BloomTerrainSource.SWITCH);
        boolean marks = !seeThrough && BloomPass.marking();
        if (location >= 0) {
            GL20.glUniform1i(location, !marks ? 0 : BloomDark.test() ? 2 : 1);
        } else if (marks) {
            BloomPass.terrainFailed(new IllegalStateException("Sodium's terrain shader does not have the bloom's code"));
        }
    }
}
