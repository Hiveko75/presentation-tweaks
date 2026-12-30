package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

/** The declared parameter type and the matching entity layout for Sodium's bulk writer. */
final class MeshLayout {
    static final Class<VertexFormat> TYPE = VertexFormat.class;
    static final VertexFormat FORMAT = DefaultVertexFormat.ENTITY;

    private MeshLayout() {}
}
