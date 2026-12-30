package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;

/** The declared parameter type and the matching entity layout for Sodium's bulk writer. */
final class MeshLayout {
    static final Class<VertexFormat> TYPE = VertexFormat.class;
    static final VertexFormat FORMAT = EntityVertex.FORMAT;

    private MeshLayout() {}
}
