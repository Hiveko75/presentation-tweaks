package io.github.hiveko.presentationtweaks.bloom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL20;

/**
 * The bloom's shaders on Minecraft 1.21.1. The mod's shader files are the ones 1.21.11 to 26.2 use; this version's
 * shader language and its way of handing values over are older, so the text is brought into that form when a shader
 * is made: a block of values becomes plain uniforms, and the two fog distances become this version's one.
 *
 * <p>The game only knows a shader by a name in its own folder, together with a list of its values in a json file. Both
 * are made here in memory ({@link Sources}) and handed to the game's own shader class. A mark's vertex stage is the
 * game's shader for the thing that is marked, as it is in use (also a resource pack's), so the mark lands on the
 * same pixels.</p>
 *
 * <p>Render thread only. Shaders are kept until the resources are loaded again.</p>
 */
public final class BloomShaders {
    private static final String OWN = "presentation-tweaks";
    private static final Pattern IMPORT = Pattern.compile("#moj_import <presentation-tweaks:([^>]+)>");
    private static final Pattern BLOCK = Pattern.compile("layout\\(std140\\) uniform \\w+ \\{(.*?)\\};", Pattern.DOTALL);
    private static final Pattern MEMBER = Pattern.compile("(\\w+)\\s+(\\w+)\\s*;\\s*");
    private static final Pattern DECLARED = Pattern.compile("(?m)^\\s*uniform [^;]*;.*$");
    private static final Pattern OUT = Pattern.compile("(?m)^\\s*out \\w+ (\\w+);");
    private static final String FOG = """
            uniform float FogStart;
            uniform float FogEnd;
            uniform vec4 FogColor;
            """;
    /** What the fog covers of a pixel: the weight of the game's {@code linear_fog}. */
    private static final String FOGGED = "((vertexDistance <= FogStart ? 0.0 : vertexDistance < FogEnd"
            + " ? smoothstep(FogStart, FogEnd, vertexDistance) : 1.0) * FogColor.a)";

    private static final Map<String, ShaderInstance> MADE = new HashMap<>();

    private BloomShaders() {}

    /** A shader that draws a whole picture. {@code uniforms}: each value's name and how many floats it has. */
    public static ShaderInstance screen(String name, List<String> samplers, Map<String, Integer> uniforms) throws IOException {
        ShaderInstance made = MADE.get(name);
        if (made != null) return made;
        ResourceProvider game = Minecraft.getInstance().getResourceManager();
        ResourceLocation file = own("post/" + name + ".fsh");
        String fragment = convert(game, text(game, file), "PT_KEEP_PRECISION");
        String vertex = text(game, ResourceLocation.withDefaultNamespace("shaders/core/presentation_tweaks_fxaa.vsh"));
        JsonObject json = new JsonObject();
        JsonArray pictures = new JsonArray();
        for (String sampler : samplers) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", sampler);
            pictures.add(entry);
        }
        json.add("samplers", pictures);
        JsonArray values = new JsonArray();
        uniforms.forEach((uniform, count) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", uniform);
            entry.addProperty("type", "float");
            entry.addProperty("count", count);
            JsonArray zero = new JsonArray();
            for (int i = 0; i < count; i++) zero.add(0f);
            entry.add("values", zero);
            values.add(entry);
        });
        json.add("uniforms", values);
        return make(name, game, game.getResourceOrThrow(file).source(), json, vertex, fragment, DefaultVertexFormat.POSITION);
    }

    /** The mark of an item or a mob: the game's shader for cut-out mobs with this mod's fragment stage. */
    static ShaderInstance mark(String name, String file, String... defines) throws IOException {
        return withOwnFragment(name, "rendertype_entity_cutout", file, DefaultVertexFormat.NEW_ENTITY, defines);
    }

    /** The sun and the moon: the game's shader for them with this mod's fragment stage. */
    static ShaderInstance sky(String name, String... defines) throws IOException {
        return withOwnFragment(name, "position_tex", "bloom_sky_light", DefaultVertexFormat.POSITION_TEX, defines);
    }

    private static ShaderInstance withOwnFragment(String name, String base, String file, VertexFormat format,
                                                  String... defines) throws IOException {
        ShaderInstance made = MADE.get(name);
        if (made != null) return made;
        ResourceProvider game = Minecraft.getInstance().getResourceManager();
        JsonObject json = json(game, base);
        return make(name, game, source(game, base), json, stage(game, json, "vertex", ".vsh"),
                convert(game, text(game, own("core/" + file + ".fsh")), defines), format);
    }

    /** The game's particle shader, or a resource pack's, with the bloom's code in both stages. */
    static ShaderInstance particle(String name, String... defines) throws IOException {
        ShaderInstance made = MADE.get(name);
        if (made != null) return made;
        ResourceProvider game = Minecraft.getInstance().getResourceManager();
        JsonObject json = json(game, "particle");
        String vertex = stage(game, json, "vertex", ".vsh");
        String lit = BloomShaderText.withPlaceLight(vertex, "out vec4 vertexColor;", "PT_BLOOM_PARTICLE", "pt_ParticleAmbient");
        String fragment = stage(game, json, "fragment", ".fsh");
        String marked = particleFragment(fragment);
        if (lit.equals(vertex) || marked.equals(fragment))
            throw new IOException("The particle shader in use has no place for the bloom's code (a resource pack's own?)");
        return make(name, game, source(game, "particle"), json, define(lit, defines), define(marked, defines),
                DefaultVertexFormat.PARTICLE);
    }

    static String particleFragment(String source) {
        int declared = source.indexOf("in vec4 vertexColor;");
        int end = BloomShaderText.mainEnd(source, "fragColor = linear_fog(color,");
        if (declared < 0 || end < declared || !source.contains("vertexDistance;")) return source;
        String mark = "\n{\n    float pt_clear = 1.0 - " + FOGGED + ";\n" + BloomShaderText.PARTICLE_MARK + "}\n";
        return BloomTerrainSource.afterLine(source.substring(0, end) + mark + source.substring(end), declared,
                "\n#ifdef PT_BLOOM_DARK\nin float pt_ParticleAmbient;\n#endif");
    }

    /** Track the current include path only. Sibling imports may legitimately share an include. */
    private static String expand(ResourceProvider game, String source, Set<ResourceLocation> active) throws IOException {
        Matcher found = IMPORT.matcher(source.replace("\r\n", "\n"));
        StringBuilder result = new StringBuilder();
        while (found.find()) {
            ResourceLocation file = own("include/" + found.group(1));
            if (active.size() >= 64 || !active.add(file)) throw new IOException("Invalid bloom include chain at " + file);
            String included = expand(game, text(game, file), active);
            active.remove(file);
            found.appendReplacement(result, Matcher.quoteReplacement(included));
        }
        return found.appendTail(result).toString();
    }

    /** One of this mod's fragment shaders in this version's form. */
    static String convert(ResourceProvider game, String source, String... defines) throws IOException {
        String text = expand(game, source, new HashSet<>());
        text = text.replace("#moj_import <minecraft:fog.glsl>\n", FOG)
                .replace("#moj_import <minecraft:dynamictransforms.glsl>\n", "uniform vec4 ColorModulator;\n")
                .replace("in float sphericalVertexDistance;\nin float cylindricalVertexDistance;\n", "in float vertexDistance;\n")
                .replaceAll("total_fog_value\\([^)]*\\)", Matcher.quoteReplacement(FOGGED))
                // The item marks are drawn with the place's sky light and no block light, so the light map's colour
                // is what the newer versions work out as this value.
                .replace("in float pt_ItemAmbient;\n", "in vec4 lightMapColor;\n"
                        + "#define pt_ItemAmbient max(lightMapColor.r, max(lightMapColor.g, lightMapColor.b))\n");
        Matcher block = BLOCK.matcher(text);
        StringBuilder plain = new StringBuilder();
        while (block.find()) {
            String members = block.group(1).replaceAll("//[^\n]*", "").trim();
            block.appendReplacement(plain, Matcher.quoteReplacement(MEMBER.matcher(members).replaceAll("uniform $1 $2;\n")));
        }
        block.appendTail(plain);
        return define(plain.toString(), defines);
    }

    /** The defines go right behind the version, which is this version's own. */
    static String define(String source, String... defines) {
        int version = source.indexOf("#version");
        if (version < 0) return source;
        StringBuilder head = new StringBuilder("#version 150\n");
        for (String define : defines) head.append("#define ").append(define).append('\n');
        int end = source.indexOf('\n', version);
        return source.substring(0, version) + head + source.substring(end + 1);
    }

    private static ShaderInstance make(String name, ResourceProvider game, PackResources pack, JsonObject json,
                                       String vertex, String fragment, VertexFormat format) throws IOException {
        // The game keeps the stages of all its shaders by name, so each of these has a name of its own.
        String unique = "pt_" + name;
        json.addProperty("vertex", unique);
        json.addProperty("fragment", unique);
        dropUnused(json, vertex, fragment);
        ShaderInstance shader = new ShaderInstance(new Sources(game, pack, Map.of(
                core(unique + ".json"), json.toString(), core(unique + ".vsh"), vertex, core(unique + ".fsh"), fragment)),
                unique, format);
        // the game only logs a program whose stages do not fit together
        if (GL20.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS) == 0) {
            shader.close();
            throw new IOException("The bloom's shader " + name + " could not be linked");
        }
        MADE.put(name, shader);
        return shader;
    }

    /**
     * A mark's fragment stage reads less than the game's: takes out the pictures and values the program then does
     * not have, for each of which the game would log a warning. What a value of the vertex stage that nobody reads is
     * worked out from does not count as used.
     */
    private static void dropUnused(JsonObject json, String vertex, String fragment) {
        String used = DECLARED.matcher(vertex).replaceAll("");
        for (Matcher out = OUT.matcher(vertex); out.find();) {
            // the marks read the light map only for "only in the dark"
            if (!word(out.group(1)).matcher(fragment).find()
                    || out.group(1).equals("lightMapColor") && !fragment.contains("#define PT_BLOOM_DARK"))
                used = used.replaceAll("\\b" + out.group(1) + "\\s*=[^;]*;", "");
        }
        used += DECLARED.matcher(fragment).replaceAll("");
        for (String key : new String[] {"samplers", "uniforms"}) {
            if (!json.has(key)) continue;
            JsonArray kept = new JsonArray();
            for (JsonElement entry : json.getAsJsonArray(key)) {
                if (word(entry.getAsJsonObject().get("name").getAsString()).matcher(used).find()) kept.add(entry);
            }
            json.add(key, kept);
        }
    }

    private static Pattern word(String name) { return Pattern.compile("\\b" + Pattern.quote(name) + "\\b"); }

    /** The resources were loaded again, a setting changed after a failure, or the game closes. */
    public static void close() {
        MADE.values().forEach(ShaderInstance::close);
        MADE.clear();
    }

    private static ResourceLocation own(String path) {
        return ResourceLocation.fromNamespaceAndPath(OWN, "shaders/" + path);
    }

    private static ResourceLocation core(String file) {
        return ResourceLocation.withDefaultNamespace("shaders/core/" + file);
    }

    private static PackResources source(ResourceProvider game, String shader) throws IOException {
        return game.getResourceOrThrow(core(shader + ".json")).source();
    }

    private static JsonObject json(ResourceProvider game, String shader) throws IOException {
        try {
            return JsonParser.parseString(text(game, core(shader + ".json"))).getAsJsonObject();
        } catch (RuntimeException malformed) {
            throw new IOException("The shader " + shader + " in use cannot be read", malformed);
        }
    }

    private static String stage(ResourceProvider game, JsonObject json, String key, String ending) throws IOException {
        if (!json.has(key)) throw new IOException("The shader in use names no " + key + " stage");
        return text(game, core(json.get(key).getAsString() + ending));
    }

    private static String text(ResourceProvider game, ResourceLocation id) throws IOException {
        try (InputStream in = game.getResourceOrThrow(id).open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The files made here, and the game's for everything they include. */
    private record Sources(ResourceProvider game, PackResources pack, Map<ResourceLocation, String> made) implements ResourceProvider {
        @Override
        public Optional<Resource> getResource(ResourceLocation id) {
            String text = made.get(id);
            if (text == null) return game.getResource(id);
            return Optional.of(new Resource(pack, () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))));
        }
    }
}
