package io.github.halffocused.diamond_is_uncraftable.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * A glTF mesh with no skeleton. Each triangle is locked to one rigid bone, so a punch
 * rotates the whole arm instead of stretching vertices between the arm and the chest.
 */
public final class RigidGlb {
    public static final int HEAD = 0;
    public static final int TORSO = 1;
    public static final int ARM_R = 2;
    public static final int ARM_L = 3;
    public static final int LEG_R = 4;
    public static final int LEG_L = 5;
    public static final int FORE_R = 6;
    public static final int FORE_L = 7;
    public static final int HAND_R = 8;
    public static final int HAND_L = 9;
    public static final int FINGER_R = 10;
    public static final int FINGER_L = 11;

    public final float[] positions;
    public final float[] normals;
    public final float[] uvs;
    public final int[] indices;
    public final int[] triangleBone;
    public final byte[] png;
    public final float[] rightPivot = new float[3];
    public final float[] leftPivot = new float[3];
    public final float[] rightElbow = new float[3];
    public final float[] leftElbow = new float[3];
    public final float[] rightWrist = new float[3];
    public final float[] leftWrist = new float[3];
    public final float[] rightKnuckle = new float[3];
    public final float[] leftKnuckle = new float[3];
    public final float[] rightHip = new float[3];
    public final float[] leftHip = new float[3];
    private static final float[] DELTA_A = new float[3];
    private static final float[] DELTA_B = new float[3];
    private static final float[] DELTA_C = new float[3];

    private RigidGlb(float[] positions, float[] normals, float[] uvs, int[] indices, int[] triangleBone, byte[] png) {
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
        this.triangleBone = triangleBone;
        this.png = png;
        joint(0.24F, 0.36F, true, rightPivot);
        joint(0.24F, 0.36F, false, leftPivot);
        joint(0.58F, 0.68F, true, rightElbow);
        joint(0.58F, 0.68F, false, leftElbow);
        joint(0.74F, 0.84F, true, rightWrist);
        joint(0.74F, 0.84F, false, leftWrist);
        joint(0.86F, 0.94F, true, rightKnuckle);
        joint(0.86F, 0.94F, false, leftKnuckle);
        average(LEG_R, 0.70F, rightHip);
        average(LEG_L, 0.70F, leftHip);
    }

    public static RigidGlb read(InputStream input) throws IOException {
        byte[] file = input.readAllBytes();
        if (file.length < 20) {
            throw new IOException("GLB file is empty");
        }
        ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        if (header.getInt(0) != 0x46546C67) {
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
        float scale = 2.0F / Math.max(0.001F, maxY - minY);
        for (int i = 0; i < positions.length; i += 3) {
            positions[i] *= scale;
            positions[i + 1] = (positions[i + 1] - minY) * scale;
            positions[i + 2] *= scale;
        }

        int[] triangleBone = new int[indices.length / 3];
        for (int triangle = 0; triangle < triangleBone.length; triangle++) {
            float x = 0.0F;
            float y = 0.0F;
            boolean arm = true;
            for (int corner = 0; corner < 3; corner++) {
                int vertex = indices[triangle * 3 + corner] * 3;
                float vx = positions[vertex];
                float vy = positions[vertex + 1];
                x += vx;
                y += vy;
                if (!(vy > 1.40F && vy < 1.66F && Math.abs(vx) > 0.24F)) {
                    arm = false;
                }
            }
            if (arm) {
                float centerX = x / 3.0F;
                boolean hand = true;
                boolean finger = true;
                for (int corner = 0; corner < 3; corner++) {
                    int vertex = indices[triangle * 3 + corner] * 3;
                    float ax = Math.abs(positions[vertex]);
                    if (ax <= 0.80F) {
                        hand = false;
                    }
                    if (ax <= 0.90F) {
                        finger = false;
                    }
                }
                if (finger) {
                    triangleBone[triangle] = centerX > 0.0F ? FINGER_R : FINGER_L;
                } else if (hand) {
                    triangleBone[triangle] = centerX > 0.0F ? HAND_R : HAND_L;
                } else if (Math.abs(centerX) < 0.62F) {
                    triangleBone[triangle] = centerX > 0.0F ? ARM_R : ARM_L;
                } else {
                    triangleBone[triangle] = centerX > 0.0F ? FORE_R : FORE_L;
                }
            } else {
                triangleBone[triangle] = boneOf(x / 3.0F, y / 3.0F);
            }
        }
        int imageView = root.getAsJsonArray("images").get(0).getAsJsonObject().get("bufferView").getAsInt();
        byte[] png = viewBytes(bin, views.get(imageView).getAsJsonObject());
        return new RigidGlb(positions, normals, uvs, indices, triangleBone, png);
    }

    /**
     * The source pose is a T. A shared angle hangs the arm straight. A larger forearm angle bends the elbow.
     * A larger hand angle cocks the palm. A larger finger angle curls the fingertips back into a fist.
     * The shoulder pads stay on the torso.
     */
    public void transform(int vertex, int bone, float rightUpper, float rightFore, float rightHand, float rightFinger, float leftUpper, float leftFore, float leftHand, float leftFinger, float legSwing, boolean normal, float[] out) {
        int position = vertex * 3;
        float x = (normal ? normals : positions)[position];
        float y = (normal ? normals : positions)[position + 1];
        float z = (normal ? normals : positions)[position + 2];
        if (bone == ARM_R) {
            swingArm(x, y, z, rightPivot, rightUpper, true, normal, out);
        } else if (bone == FORE_R) {
            swingFore(x, y, z, rightPivot, rightElbow, rightUpper, rightFore, true, normal, out);
        } else if (bone == HAND_R) {
            swingHand(x, y, z, rightPivot, rightElbow, rightWrist, rightUpper, rightFore, rightHand, true, normal, out);
        } else if (bone == FINGER_R) {
            swingFinger(x, y, z, rightPivot, rightElbow, rightWrist, rightKnuckle, rightUpper, rightFore, rightHand, rightFinger, true, normal, out);
        } else if (bone == ARM_L) {
            swingArm(x, y, z, leftPivot, leftUpper, false, normal, out);
        } else if (bone == FORE_L) {
            swingFore(x, y, z, leftPivot, leftElbow, leftUpper, leftFore, false, normal, out);
        } else if (bone == HAND_L) {
            swingHand(x, y, z, leftPivot, leftElbow, leftWrist, leftUpper, leftFore, leftHand, false, normal, out);
        } else if (bone == FINGER_L) {
            swingFinger(x, y, z, leftPivot, leftElbow, leftWrist, leftKnuckle, leftUpper, leftFore, leftHand, leftFinger, false, normal, out);
        } else if (bone == LEG_R) {
            swingLeg(x, y, z, rightHip, -legSwing, normal, out);
        } else if (bone == LEG_L) {
            swingLeg(x, y, z, leftHip, legSwing, normal, out);
        } else {
            out[0] = x;
            out[1] = y;
            out[2] = z;
        }
    }

    private void joint(float inner, float outer, boolean right, float[] out) {
        float x = 0.0F;
        float y = 0.0F;
        float z = 0.0F;
        int count = 0;
        for (int vertex = 0; vertex < positions.length / 3; vertex++) {
            float vx = positions[vertex * 3];
            float vy = positions[vertex * 3 + 1];
            float vz = positions[vertex * 3 + 2];
            float ax = right ? vx : -vx;
            if (vy <= 1.40F || vy >= 1.66F || ax <= inner || ax >= outer) {
                continue;
            }
            x += vx;
            y += vy;
            z += vz;
            count++;
        }
        if (count == 0) {
            float signed = right ? 1.0F : -1.0F;
            out[0] = signed * (inner + outer) * 0.5F;
            out[1] = 1.53F;
            out[2] = 0.0F;
            return;
        }
        out[0] = x / count;
        out[1] = y / count;
        out[2] = z / count;
    }

    private void average(int bone, float minY, float[] out) {
        float x = 0.0F;
        float y = 0.0F;
        float z = 0.0F;
        int count = 0;
        for (int vertex = 0; vertex < positions.length / 3; vertex++) {
            float vx = positions[vertex * 3];
            float vy = positions[vertex * 3 + 1];
            float vz = positions[vertex * 3 + 2];
            if (boneOf(vx, vy) != bone || vy < minY) {
                continue;
            }
            x += vx;
            y += vy;
            z += vz;
            count++;
        }
        if (count == 0) {
            out[0] = bone == LEG_R ? 0.12F : -0.12F;
            out[1] = 0.94F;
            out[2] = 0.0F;
            return;
        }
        out[0] = x / count;
        out[1] = y / count;
        out[2] = z / count;
    }

    private static int boneOf(float x, float y) {
        if (y >= 1.70F && Math.abs(x) < 0.30F) {
            return HEAD;
        }
        if (y >= 0.94F) {
            return TORSO;
        }
        return x >= 0.0F ? LEG_R : LEG_L;
    }

    /**
     * Always a right angle around an axis in the YZ plane, which carries a sideways arm onto {@code angle}.
     */
    private static void swingArm(float x, float y, float z, float[] pivot, float angle, boolean right, boolean normal, float[] out) {
        float ox = normal ? x : x - pivot[0];
        float oy = normal ? y : y - pivot[1];
        float oz = normal ? z : z - pivot[2];
        float sine = Mth.sin(angle);
        float cosine = Mth.cos(angle);
        float axisY = right ? -sine : sine;
        float axisZ = right ? -cosine : cosine;
        float dot = axisY * oy + axisZ * oz;
        float cx = axisY * oz - axisZ * oy;
        float cy = axisZ * ox;
        float cz = -axisY * ox;
        out[0] = dot * 0.0F + cx;
        out[1] = axisY * dot + cy;
        out[2] = axisZ * dot + cz;
        if (!normal) {
            out[0] += pivot[0];
            out[1] += pivot[1];
            out[2] += pivot[2];
        }
    }

    private static void swingFore(float x, float y, float z, float[] shoulder, float[] elbow, float upper, float fore, boolean right, boolean normal, float[] out) {
        if (normal) {
            swingDelta(x, y, z, fore, right, out);
            return;
        }
        swingDelta(elbow[0] - shoulder[0], elbow[1] - shoulder[1], elbow[2] - shoulder[2], upper, right, DELTA_A);
        swingDelta(x - elbow[0], y - elbow[1], z - elbow[2], fore, right, DELTA_B);
        out[0] = shoulder[0] + DELTA_A[0] + DELTA_B[0];
        out[1] = shoulder[1] + DELTA_A[1] + DELTA_B[1];
        out[2] = shoulder[2] + DELTA_A[2] + DELTA_B[2];
    }

    private static void swingHand(float x, float y, float z, float[] shoulder, float[] elbow, float[] wrist, float upper, float fore, float hand, boolean right, boolean normal, float[] out) {
        if (normal) {
            swingDelta(x, y, z, hand, right, out);
            return;
        }
        swingDelta(elbow[0] - shoulder[0], elbow[1] - shoulder[1], elbow[2] - shoulder[2], upper, right, DELTA_A);
        swingDelta(wrist[0] - elbow[0], wrist[1] - elbow[1], wrist[2] - elbow[2], fore, right, DELTA_B);
        swingDelta(x - wrist[0], y - wrist[1], z - wrist[2], hand, right, DELTA_C);
        out[0] = shoulder[0] + DELTA_A[0] + DELTA_B[0] + DELTA_C[0];
        out[1] = shoulder[1] + DELTA_A[1] + DELTA_B[1] + DELTA_C[1];
        out[2] = shoulder[2] + DELTA_A[2] + DELTA_B[2] + DELTA_C[2];
    }

    private static void swingFinger(float x, float y, float z, float[] shoulder, float[] elbow, float[] wrist, float[] knuckle, float upper, float fore, float hand, float finger, boolean right, boolean normal, float[] out) {
        if (normal) {
            swingDelta(x, y, z, finger, right, out);
            return;
        }
        swingDelta(elbow[0] - shoulder[0], elbow[1] - shoulder[1], elbow[2] - shoulder[2], upper, right, DELTA_A);
        swingDelta(wrist[0] - elbow[0], wrist[1] - elbow[1], wrist[2] - elbow[2], fore, right, DELTA_B);
        swingDelta(knuckle[0] - wrist[0], knuckle[1] - wrist[1], knuckle[2] - wrist[2], hand, right, DELTA_C);
        float kx = DELTA_C[0];
        float ky = DELTA_C[1];
        float kz = DELTA_C[2];
        swingDelta(x - knuckle[0], y - knuckle[1], z - knuckle[2], finger, right, DELTA_C);
        out[0] = shoulder[0] + DELTA_A[0] + DELTA_B[0] + kx + DELTA_C[0];
        out[1] = shoulder[1] + DELTA_A[1] + DELTA_B[1] + ky + DELTA_C[1];
        out[2] = shoulder[2] + DELTA_A[2] + DELTA_B[2] + kz + DELTA_C[2];
    }

    private static void swingDelta(float ox, float oy, float oz, float angle, boolean right, float[] out) {
        float sine = Mth.sin(angle);
        float cosine = Mth.cos(angle);
        float axisY = right ? -sine : sine;
        float axisZ = right ? -cosine : cosine;
        float dot = axisY * oy + axisZ * oz;
        out[0] = axisY * oz - axisZ * oy;
        out[1] = axisY * dot + axisZ * ox;
        out[2] = axisZ * dot - axisY * ox;
    }

    private static void swingLeg(float x, float y, float z, float[] hip, float angle, boolean normal, float[] out) {
        float oy = normal ? y : y - hip[1];
        float oz = normal ? z : z - hip[2];
        float sine = Mth.sin(angle);
        float cosine = Mth.cos(angle);
        out[0] = x;
        out[1] = oy * cosine - oz * sine;
        out[2] = oy * sine + oz * cosine;
        if (!normal) {
            out[0] += 0.0F;
            out[1] += hip[1];
            out[2] += hip[2];
        }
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
