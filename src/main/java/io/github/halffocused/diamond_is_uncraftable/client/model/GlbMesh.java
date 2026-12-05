package io.github.halffocused.diamond_is_uncraftable.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Reads the single textured triangle mesh stored in a glTF binary (.glb) file.
 * Positions are scaled so the mesh stands about 2 blocks tall with its feet at y = 0.
 */
public final class GlbMesh {
    public static final int PART_TORSO = 0;
    public static final int PART_HEAD = 1;
    public static final int PART_ARM_POS = 2;
    public static final int PART_ARM_NEG = 3;
    public static final int PART_LEG_POS = 4;
    public static final int PART_LEG_NEG = 5;

    public final float[] positions;
    public final float[] normals;
    public final float[] uvs;
    public final int[] indices;
    public final int[] parts;
    public final byte[] png;

    private GlbMesh(float[] positions, float[] normals, float[] uvs, int[] indices, int[] parts, byte[] png) {
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
        this.parts = parts;
        this.png = png;
    }

    public static GlbMesh read(InputStream input) throws IOException {
        byte[] file = input.readAllBytes();
        if (file.length < 20) {
            throw new IOException("GLB file is empty");
        }
        ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        int magic = header.getInt(0);
        if (magic != 0x46546C67) {
            throw new IOException("Not a GLB file");
        }
        int offset = 12;
        byte[] jsonBytes = null;
        byte[] bin = null;
        while (offset + 8 <= file.length) {
            int chunkLength = header.getInt(offset);
            int chunkType = header.getInt(offset + 4);
            offset += 8;
            byte[] chunk = new byte[chunkLength];
            System.arraycopy(file, offset, chunk, 0, chunkLength);
            offset += chunkLength;
            if (chunkType == 0x4E4F534A) {
                jsonBytes = chunk;
            } else if (chunkType == 0x004E4942) {
                bin = chunk;
            }
        }
        if (jsonBytes == null || bin == null) {
            throw new IOException("GLB is missing its JSON or binary chunk");
        }

        JsonObject root = JsonParser.parseString(new String(jsonBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray views = root.getAsJsonArray("bufferViews");
        JsonArray accessors = root.getAsJsonArray("accessors");
        JsonObject primitive = root.getAsJsonArray("meshes").get(0).getAsJsonObject()
                .getAsJsonArray("primitives").get(0).getAsJsonObject();
        JsonObject attributes = primitive.getAsJsonObject("attributes");

        int[] indices = readInts(bin, views, accessors.get(primitive.get("indices").getAsInt()).getAsJsonObject());
        float[] positions = readFloats(bin, views, accessors.get(attributes.get("POSITION").getAsInt()).getAsJsonObject(), 3);
        float[] uvs = readFloats(bin, views, accessors.get(attributes.get("TEXCOORD_0").getAsInt()).getAsJsonObject(), 2);
        float[] normals = readFloats(bin, views, accessors.get(attributes.get("NORMAL").getAsInt()).getAsJsonObject(), 3);

        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int i = 1; i < positions.length; i += 3) {
            minY = Math.min(minY, positions[i]);
            maxY = Math.max(maxY, positions[i]);
        }
        float height = Math.max(0.001F, maxY - minY);
        float scale = 2.0F / height;
        for (int i = 0; i < positions.length; i += 3) {
            positions[i] *= scale;
            positions[i + 1] = (positions[i + 1] - minY) * scale;
            positions[i + 2] *= scale;
        }

        int[] parts = classifyParts(positions);
        int imageView = root.getAsJsonArray("images").get(0).getAsJsonObject().get("bufferView").getAsInt();
        byte[] png = viewBytes(bin, views.get(imageView).getAsJsonObject());
        return new GlbMesh(positions, normals, uvs, indices, parts, png);
    }

    /**
     * The source mesh is a T-pose. Split it so the arms, head and legs can be posed separately.
     */
    private static int[] classifyParts(float[] positions) {
        int[] parts = new int[positions.length / 3];
        for (int vertex = 0; vertex < parts.length; vertex++) {
            float x = positions[vertex * 3];
            float y = positions[vertex * 3 + 1];
            if (y >= 1.52F && Math.abs(x) < 0.36F) {
                parts[vertex] = PART_HEAD;
            } else if (y >= 0.98F && y <= 1.48F && x > 0.30F) {
                parts[vertex] = PART_ARM_POS;
            } else if (y >= 0.98F && y <= 1.48F && x < -0.30F) {
                parts[vertex] = PART_ARM_NEG;
            } else if (y < 0.98F && x >= 0.0F) {
                parts[vertex] = PART_LEG_POS;
            } else if (y < 0.98F) {
                parts[vertex] = PART_LEG_NEG;
            } else {
                parts[vertex] = PART_TORSO;
            }
        }
        return parts;
    }

    public static GlbMesh read(byte[] bytes) throws IOException {
        return read(new ByteArrayInputStream(bytes));
    }

    private static byte[] viewBytes(byte[] bin, JsonObject view) {
        int start = view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0;
        int length = view.get("byteLength").getAsInt();
        byte[] out = new byte[length];
        System.arraycopy(bin, start, out, 0, length);
        return out;
    }

    private static ByteBuffer viewBuffer(byte[] bin, JsonArray views, JsonObject accessor) {
        JsonObject view = views.get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int start = (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0)
                + (accessor.has("byteOffset") ? accessor.get("byteOffset").getAsInt() : 0);
        int length = view.get("byteLength").getAsInt();
        return ByteBuffer.wrap(bin, start, length).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static int[] readInts(byte[] bin, JsonArray views, JsonObject accessor) {
        int count = accessor.get("count").getAsInt();
        ByteBuffer buffer = viewBuffer(bin, views, accessor);
        int[] values = new int[count];
        int component = accessor.get("componentType").getAsInt();
        for (int i = 0; i < count; i++) {
            if (component == 5123) {
                values[i] = Short.toUnsignedInt(buffer.getShort());
            } else if (component == 5121) {
                values[i] = Byte.toUnsignedInt(buffer.get());
            } else {
                values[i] = buffer.getInt();
            }
        }
        return values;
    }

    private static float[] readFloats(byte[] bin, JsonArray views, JsonObject accessor, int components) {
        int count = accessor.get("count").getAsInt();
        ByteBuffer buffer = viewBuffer(bin, views, accessor);
        float[] values = new float[count * components];
        for (int i = 0; i < values.length; i++) {
            values[i] = buffer.getFloat();
        }
        return values;
    }
}
