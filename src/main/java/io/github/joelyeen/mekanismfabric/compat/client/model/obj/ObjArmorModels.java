package io.github.joelyeen.mekanismfabric.compat.client.model.obj;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wavefront OBJ reader for Mekanism's MekaSuit-style {@code models/*.json} definitions (which use NeoForge's OBJ loader
 * metadata format: {@code model}, {@code flip_v}, {@code textures}, optional {@code transform.translation}).
 * Produces immutable named-group models of quads with resolved PNG textures, so MekaSuit armor and wind-generator
 * block/item renderers can draw them natively on Fabric without a baked OBJ model loader.
 */
public final class ObjArmorModels {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/obj");
    private static final ConcurrentMap<Identifier, Model> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentMap<Identifier, Model> BLOCK_CACHE = new ConcurrentHashMap<>();
    public static final Model EMPTY = new Model(Collections.emptyMap());

    private ObjArmorModels() {
    }

    /**
     * One quad. Positions are in block space after the Z rotation (x' = 1 - x, y' = 1 - y, z' = z) for armor, or with
     * {@code translation} applied for block models. Uvs are already v-flipped when requested; triangles repeat their last vertex.
     */
    public record Quad(float[] x, float[] y, float[] z, float[] u, float[] v, float nx, float ny, float nz, Identifier texture) {
    }

    public static final class Model {

        private final Map<String, List<Quad>> parts;

        Model(Map<String, List<Quad>> parts) {
            Map<String, List<Quad>> copy = new LinkedHashMap<>();
            for (Map.Entry<String, List<Quad>> entry : parts.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), List.copyOf(entry.getValue()));
                }
            }
            this.parts = Collections.unmodifiableMap(copy);
        }

        public Set<String> partNames() {
            return Collections.unmodifiableSet(parts.keySet());
        }

        public List<Quad> quads(Collection<String> names) {
            if (names == null || names.isEmpty()) {
                return List.of();
            }
            List<Quad> result = new ArrayList<>();
            for (String name : names) {
                List<Quad> quads = parts.get(name);
                if (quads != null) {
                    result.addAll(quads);
                }
            }
            return List.copyOf(result);
        }
    }

    /** Clears both armor and block caches. */
    public static void clear() {
        CACHE.clear();
        BLOCK_CACHE.clear();
    }

    /** Clears only the block/item OBJ cache. */
    public static void clearBlock() {
        BLOCK_CACHE.clear();
    }

    /**
     * Block/item flavour: vertices are kept in model coordinates with optional {@code transform.translation} added
     * (no armor rotation), used by the Generators wind generator mast/blades.
     */
    public static Model getBlock(Identifier modelId) {
        if (modelId == null) {
            return EMPTY;
        }
        Model cached = BLOCK_CACHE.get(modelId);
        if (cached != null) {
            return cached;
        }
        Model loaded = loadQuietly(modelId, false);
        Model prev = BLOCK_CACHE.putIfAbsent(modelId, loaded);
        return prev != null ? prev : loaded;
    }

    /**
     * Armor flavour: vertices rotated 180 degrees about Z around the block centre so upstream per-part translations apply unchanged.
     * {@code modelId} is e.g. {@code mekanism:entity/mekasuit} (reads {@code models/entity/mekasuit.json}); an id ending in
     * {@code .obj} is read directly with default texture mapping.
     */
    public static Model get(Identifier modelId) {
        if (modelId == null) {
            return EMPTY;
        }
        Model cached = CACHE.get(modelId);
        if (cached != null) {
            return cached;
        }
        Model loaded = loadQuietly(modelId, true);
        Model prev = CACHE.putIfAbsent(modelId, loaded);
        return prev != null ? prev : loaded;
    }

    private static Model loadQuietly(Identifier id, boolean armor) {
        try {
            return load(id, armor);
        } catch (Exception e) {
            LOGGER.error("Failed to load OBJ {} model {}", armor ? "armor" : "block", id, e);
            return EMPTY;
        }
    }

    /** Group names declared by {@code o}/{@code g} statements in a raw {@code .obj} file. */
    public static Set<String> objPartNames(Identifier objFile) {
        Set<String> names = new LinkedHashSet<>();
        if (objFile == null) {
            return names;
        }
        try (BufferedReader reader = new BufferedReader(new StringReader(readText(objFile)))) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = raw.trim();
                if (line.startsWith("o ") || line.startsWith("g ")) {
                    String name = line.substring(2).trim();
                    if (!name.isEmpty()) {
                        names.add(name);
                    }
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Unable to read OBJ {}", objFile, e);
        }
        return names;
    }

    private static Model load(Identifier id, boolean armor) throws IOException {
        if (id.getPath().endsWith(".obj")) {
            Map<String, Identifier> directMaterials = loadMtlForObj(id.getNamespace(), id.getPath(), id);
            return parseObj(id, readText(id), false, directMaterials, Map.of(), armor, new float[3]);
        }
        Identifier json = Identifier.fromNamespaceAndPath(id.getNamespace(), "models/" + id.getPath() + ".json");
        JsonObject root = JsonParser.parseString(readText(json)).getAsJsonObject();
        Identifier objId = Identifier.parse(root.get("model").getAsString());
        boolean flipV = root.has("flip_v") && !root.get("flip_v").isJsonNull() && root.get("flip_v").getAsBoolean();
        Map<String, String> textures = new LinkedHashMap<>();
        if (root.has("textures") && root.get("textures").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("textures").entrySet()) {
                textures.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        float[] translation = new float[3];
        if (!armor && root.has("transform") && root.get("transform").isJsonObject()) {
            JsonObject transform = root.getAsJsonObject("transform");
            if (transform.has("translation") && transform.get("translation").isJsonArray()) {
                var array = transform.getAsJsonArray("translation");
                for (int i = 0; i < 3 && i < array.size(); i++) {
                    translation[i] = array.get(i).getAsFloat();
                }
            }
        }
        Map<String, Identifier> materials = loadMtlForObj(objId.getNamespace(), objId.getPath(), id);
        return parseObj(objId, readText(objId), flipV, materials, textures, armor, translation);
    }

    /** Reads all {@code mtllib} references of an OBJ file and maps material names to resolved texture PNG ids. */
    private static Map<String, Identifier> loadMtlForObj(String namespace, String objPath, Identifier modelId) throws IOException {
        Map<String, Identifier> materials = new LinkedHashMap<>();
        Map<String, String> textures = new HashMap<>();
        String dir = objPath.contains("/") ? objPath.substring(0, objPath.lastIndexOf('/') + 1) : "";
        try (BufferedReader reader = new BufferedReader(new StringReader(readText(Identifier.fromNamespaceAndPath(namespace, objPath))))) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = raw.trim();
                if (line.startsWith("mtllib ") || line.startsWith("mtllib\t")) {
                    String refs = line.substring(6).trim();
                    for (String ref : refs.split("\\s+")) {
                        if (ref.isEmpty()) {
                            continue;
                        }
                        Identifier mtlId = Identifier.fromNamespaceAndPath(namespace, dir + ref);
                        try {
                            parseMtl(readText(mtlId), textures, materials);
                        } catch (IOException e) {
                            LOGGER.warn("Missing material library {} for {}", mtlId, modelId);
                        }
                    }
                }
            }
        }
        return materials;
    }

    private static void parseMtl(String text, Map<String, String> textures, Map<String, Identifier> materials) throws IOException {
        String current = null;
        try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = raw.trim();
                if (line.startsWith("newmtl ")) {
                    current = line.substring(7).trim();
                } else if (current != null && line.startsWith("map_Kd ")) {
                    String ref = line.substring(7).trim();
                    String texture = ref.startsWith("#") ? textures.get(ref.substring(1)) : ref;
                    if (texture != null) {
                        materials.put(current, textureFile(texture));
                    }
                }
            }
        }
    }

    /** {@code mekanism:entity/armor/foo} -> {@code mekanism:textures/entity/armor/foo.png}. */
    private static Identifier textureFile(String texture) {
        Identifier id = Identifier.parse(texture);
        String path = id.getPath();
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }
        if (!path.endsWith(".png")) {
            path = path + ".png";
        }
        return Identifier.fromNamespaceAndPath(id.getNamespace(), path);
    }

    private static Model parseObj(Identifier id, String text, boolean flipV, Map<String, Identifier> materials, Map<String, String> textures,
          boolean armor, float[] translation) throws IOException {
        List<float[]> positions = new ArrayList<>();
        List<float[]> uvs = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();
        Map<String, List<Quad>> parts = new LinkedHashMap<>();
        Identifier fallback = !materials.isEmpty() ? materials.values().iterator().next()
              : (!textures.isEmpty() ? textureFile(textures.values().iterator().next()) : null);
        Set<String> warnedMaterials = new LinkedHashSet<>();
        String group = "default";
        Identifier texture = fallback;

        try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = raw.trim();
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int space = line.indexOf(' ');
                String cmd = space < 0 ? line : line.substring(0, space);
                String rest = space < 0 ? "" : line.substring(space + 1).trim();
                switch (cmd) {
                    case "v" -> positions.add(parseVec(rest, 3));
                    case "vt" -> uvs.add(parseVec(rest, 2));
                    case "vn" -> normals.add(parseVec(rest, 3));
                    case "o", "g" -> group = rest.isEmpty() ? "default" : rest;
                    case "usemtl" -> {
                        Identifier found = materials.get(rest);
                        if (found != null) {
                            texture = found;
                        } else {
                            if (warnedMaterials.add(rest)) {
                                LOGGER.warn("OBJ model {} uses unknown material {}", id, rest);
                            }
                            texture = fallback;
                        }
                    }
                    case "f" -> {
                        if (texture == null) {
                            continue;
                        }
                        String[] tokens = rest.split("\\s+");
                        if (tokens.length < 3) {
                            continue;
                        }
                        int[][] refs = new int[tokens.length][];
                        boolean valid = true;
                        for (int i = 0; i < tokens.length; i++) {
                            refs[i] = parseFaceRef(tokens[i], positions.size(), uvs.size(), normals.size());
                            if (refs[i][0] < 0) {
                                valid = false;
                                break;
                            }
                        }
                        if (!valid) {
                            continue;
                        }
                        List<Quad> target = parts.computeIfAbsent(group, k -> new ArrayList<>());
                        if (refs.length == 4) {
                            Quad quad = makeQuad(refs, new int[]{0, 1, 2, 3}, positions, uvs, normals, flipV, texture, armor, translation);
                            if (quad != null) {
                                target.add(quad);
                            }
                        } else {
                            //n-gon: fan of triangles with repeated last vertex
                            for (int i = 1; i < refs.length - 1; i++) {
                                Quad quad = makeQuad(refs, new int[]{0, i, i + 1, i + 1}, positions, uvs, normals, flipV, texture, armor, translation);
                                if (quad != null) {
                                    target.add(quad);
                                }
                            }
                        }
                    }
                    default -> {
                        //Other OBJ statements (s, vp, l, ...) are irrelevant for quad geometry.
                    }
                }
            }
        }
        LOGGER.debug("Loaded OBJ model {} with {} parts", id, parts.size());
        return new Model(parts);
    }

    private static float[] parseVec(String rest, int count) {
        String[] parts = rest.split("\\s+");
        float[] out = new float[count];
        for (int i = 0; i < count; i++) {
            out[i] = i < parts.length ? Float.parseFloat(parts[i]) : 0F;
        }
        return out;
    }

    /** Parses one OBJ face corner ({@code v/vt/vn}, {@code v//vn}, {@code v/vt}, {@code v}) into 0-based indices (-1 if absent/invalid). */
    private static int[] parseFaceRef(String token, int posCount, int uvCount, int normCount) {
        String[] parts = token.split("/", -1);
        int p = index(parts.length > 0 ? parts[0] : "", posCount);
        int t = parts.length > 1 && !parts[1].isEmpty() ? index(parts[1], uvCount) : -1;
        int n = parts.length > 2 && !parts[2].isEmpty() ? index(parts[2], normCount) : -1;
        return new int[]{p, t, n};
    }

    private static int index(String token, int size) {
        if (token.isEmpty()) {
            return -1;
        }
        try {
            int value = Integer.parseInt(token);
            int resolved = value < 0 ? size + value : value - 1;
            return resolved >= 0 && resolved < size ? resolved : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static @Nullable Quad makeQuad(int[][] refs, int[] corners, List<float[]> positions, List<float[]> uvs, List<float[]> normals,
          boolean flipV, Identifier texture, boolean armor, float[] translation) {
        float[] x = new float[4], y = new float[4], z = new float[4], u = new float[4], v = new float[4];
        float nx = 0, ny = 0, nz = 0;
        for (int i = 0; i < 4; i++) {
            int[] ref = refs[corners[i]];
            float[] p = positions.get(ref[0]);
            if (armor) {
                x[i] = 1 - p[0];
                y[i] = 1 - p[1];
                z[i] = p[2];
            } else {
                x[i] = p[0] + translation[0];
                y[i] = p[1] + translation[1];
                z[i] = p[2] + translation[2];
            }
            if (ref[1] >= 0) {
                float[] uv = uvs.get(ref[1]);
                u[i] = uv[0];
                v[i] = flipV ? 1 - uv[1] : uv[1];
            }
            if (ref[2] >= 0) {
                float[] n = normals.get(ref[2]);
                nx += armor ? -n[0] : n[0];
                ny += armor ? -n[1] : n[1];
                nz += n[2];
            }
        }
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-6F) {
            //No usable normals: derive a unit normal from the first non-degenerate triangle.
            float ax = x[1] - x[0], ay = y[1] - y[0], az = z[1] - z[0];
            float bx = x[2] - x[0], by = y[2] - y[0], bz = z[2] - z[0];
            nx = ay * bz - az * by;
            ny = az * bx - ax * bz;
            nz = ax * by - ay * bx;
            len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        }
        if (len > 1.0E-6F) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0;
            ny = 1;
            nz = 0;
        }
        return new Quad(x, y, z, u, v, nx, ny, nz, texture);
    }

    private static String readText(Identifier id) throws IOException {
        //Resource manager first (resource packs and mod resources), then classpath fallback (also works before resource manager exists).
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourceManager() != null) {
                var resource = mc.getResourceManager().getResource(id);
                if (resource.isPresent()) {
                    try (BufferedReader reader = resource.get().openAsReader()) {
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (sb.length() > 0) {
                                sb.append('\n');
                            }
                            sb.append(line);
                        }
                        return sb.toString();
                    }
                }
            }
        } catch (Exception ignored) {
            //Fall through to classpath lookup below.
        }
        String path = "/assets/" + id.getNamespace() + "/" + (id.getPath().startsWith("models/") ? "" : "models/") + id.getPath();
        try (InputStream stream = ObjArmorModels.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Missing resource " + id);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
