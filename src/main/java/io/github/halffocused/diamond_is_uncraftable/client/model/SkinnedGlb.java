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
import java.util.HashMap;
import java.util.Map;

/**
 * A glTF binary mesh skinned to a skeleton. Vertices stay in the bind pose and the bones move them,
 * so a punch rotates an arm instead of stretching the body.
 */
public final class SkinnedGlb {
    public static final byte POSED = 0;
    public static final byte SKIP = 1;
    public static final byte RIGID_RIGHT = 2;
    public static final byte RIGID_LEFT = 3;
    public static final byte REST = 4;

    public final float[] posedPositions;
    public final float[] posedNormals;
    public final float[] uvs;
    public final int[] indices;
    /** Per triangle: draw the skinned pose, skip the cape seam, or move the shoulder ring with the arm. */
    public final byte[] triangleKind;
    public final byte[] png;

    private final float[] restPositions;
    private final float[] restNormals;
    private final int[] joints;
    private final float[] weights;
    private final int nodeCount;
    private final int[] parents;
    private final int[][] children;
    private final float[] restT;
    private final float[] restR;
    private final float[] localT;
    private final float[] localR;
    private final float[] globalT;
    private final float[] globalR;
    private final int[] jointNodes;
    private final float[] inverseBind;
    private final float[] skinMatrices;
    private final int leftArm;
    private final int rightArm;
    private final int leftArmJoint;
    private final int rightArmJoint;
    private final int leftForeArm;
    private final int rightForeArm;
    private final int spine;
    private final float[] leftRestDir = new float[3];
    private final float[] rightRestDir = new float[3];
    private final float[] rightPunch = new float[4];
    private final float[] leftPunch = new float[4];
    private final float[] rightForePunch = new float[4];
    private final float[] leftForePunch = new float[4];
    private final float minY;
    private final float scale;
    private final Map<String, Clip> clips;
    private final float[] vec = new float[3];
    private final float[] qa = new float[4];
    private final float[] qb = new float[4];
    private final float[] qc = new float[4];
    private final float[] matrix = new float[16];

    private SkinnedGlb(float[] restPositions, float[] restNormals, float[] uvs, int[] indices, int[] joints, float[] weights,
                        int nodeCount, int[] parents, int[][] children, float[] restT, float[] restR,
                        int[] jointNodes, float[] inverseBind, int leftArm, int rightArm, int leftForeArm, int rightForeArm, int spine,
                        float minY, float scale, Map<String, Clip> clips, byte[] png, byte[] vertexSide) {
        this.restPositions = restPositions;
        this.restNormals = restNormals;
        this.uvs = uvs;
        this.indices = indices;
        this.joints = joints;
        this.weights = weights;
        this.nodeCount = nodeCount;
        this.parents = parents;
        this.children = children;
        this.restT = restT;
        this.restR = restR;
        this.localT = new float[restT.length];
        this.localR = new float[restR.length];
        this.globalT = new float[restT.length];
        this.globalR = new float[restR.length];
        this.jointNodes = jointNodes;
        this.inverseBind = inverseBind;
        this.skinMatrices = new float[inverseBind.length];
        this.leftArm = leftArm;
        this.rightArm = rightArm;
        this.leftArmJoint = jointOf(jointNodes, leftArm);
        this.rightArmJoint = jointOf(jointNodes, rightArm);
        this.leftForeArm = leftForeArm;
        this.rightForeArm = rightForeArm;
        this.spine = spine;
        this.minY = minY;
        this.scale = scale;
        this.clips = clips;
        this.png = png;
        this.posedPositions = new float[restPositions.length];
        this.posedNormals = new float[restNormals.length];
        this.triangleKind = classifyTriangles(indices, restPositions, vertexSide);
        System.arraycopy(restT, 0, localT, 0, restT.length);
        System.arraycopy(restR, 0, localR, 0, restR.length);
        computeGlobals();
        boneDirection(leftArm, leftRestDir);
        boneDirection(rightArm, rightRestDir);
        solveAim(rightArm, rightPunch, 0.35F, 0.02F, 1.0F);
        solveAim(leftArm, leftPunch, -0.35F, 0.02F, 1.0F);
    }

    public static SkinnedGlb read(InputStream input) throws IOException {
        return read(input, true);
    }

    /**
     * {@code seamLock} rewrites weights so a procedural arm swing cannot tear the cape.
     * A clip that already animates the whole skeleton should be loaded with it off.
     */
    public static SkinnedGlb read(InputStream input, boolean seamLock) throws IOException {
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
        JsonArray nodeArray = root.getAsJsonArray("nodes");
        JsonObject primitive = root.getAsJsonArray("meshes").get(0).getAsJsonObject()
                .getAsJsonArray("primitives").get(0).getAsJsonObject();
        JsonObject attributes = primitive.getAsJsonObject("attributes");
        if (!attributes.has("JOINTS_0") || !attributes.has("WEIGHTS_0") || !root.has("skins")) {
            throw new IOException("GLB has no skeleton");
        }

        float[] positions = readFloats(bin, views, accessors, attributes.get("POSITION").getAsInt());
        float[] normals = readFloats(bin, views, accessors, attributes.get("NORMAL").getAsInt());
        float[] uvs = readFloats(bin, views, accessors, attributes.get("TEXCOORD_0").getAsInt());
        int[] indices = readUnsigned(bin, views, accessors, primitive.get("indices").getAsInt(), 1);
        int[] joints = readUnsigned(bin, views, accessors, attributes.get("JOINTS_0").getAsInt(), 4);
        float[] weights = readFloats(bin, views, accessors, attributes.get("WEIGHTS_0").getAsInt());

        int nodeCount = nodeArray.size();
        int[] parents = new int[nodeCount];
        int[] childCounts = new int[nodeCount];
        for (int index = 0; index < nodeCount; index++) {
            parents[index] = -1;
        }
        for (int index = 0; index < nodeCount; index++) {
            JsonObject node = nodeArray.get(index).getAsJsonObject();
            if (!node.has("children")) {
                continue;
            }
            JsonArray childList = node.getAsJsonArray("children");
            childCounts[index] = childList.size();
            for (int child = 0; child < childList.size(); child++) {
                parents[childList.get(child).getAsInt()] = index;
            }
        }
        int[][] children = new int[nodeCount][];
        int[] filled = new int[nodeCount];
        for (int index = 0; index < nodeCount; index++) {
            children[index] = new int[childCounts[index]];
        }
        for (int index = 0; index < nodeCount; index++) {
            int parent = parents[index];
            if (parent >= 0) {
                children[parent][filled[parent]++] = index;
            }
        }

        float[] restT = new float[nodeCount * 3];
        float[] restR = new float[nodeCount * 4];
        String[] names = new String[nodeCount];
        int leftArm = -1;
        int rightArm = -1;
        int leftForeArm = -1;
        int rightForeArm = -1;
        int spine = -1;
        for (int index = 0; index < nodeCount; index++) {
            JsonObject node = nodeArray.get(index).getAsJsonObject();
            if (node.has("translation")) {
                JsonArray translation = node.getAsJsonArray("translation");
                restT[index * 3] = translation.get(0).getAsFloat();
                restT[index * 3 + 1] = translation.get(1).getAsFloat();
                restT[index * 3 + 2] = translation.get(2).getAsFloat();
            }
            int rotation = index * 4;
            restR[rotation + 3] = 1.0F;
            if (node.has("rotation")) {
                JsonArray value = node.getAsJsonArray("rotation");
                restR[rotation] = value.get(0).getAsFloat();
                restR[rotation + 1] = value.get(1).getAsFloat();
                restR[rotation + 2] = value.get(2).getAsFloat();
                restR[rotation + 3] = value.get(3).getAsFloat();
                normalizeQuat(restR, rotation);
            }
            String name = node.has("name") ? node.get("name").getAsString() : "";
            names[index] = name;
            if (name.endsWith("LeftForeArm")) {
                leftForeArm = index;
            } else if (name.endsWith("RightForeArm")) {
                rightForeArm = index;
            } else if (name.endsWith("LeftArm")) {
                leftArm = index;
            } else if (name.endsWith("RightArm")) {
                rightArm = index;
            } else if (name.endsWith("Spine") && !name.contains("Spine1") && !name.contains("Spine2")) {
                spine = index;
            }
        }
        if (leftArm < 0 || rightArm < 0) {
            throw new IOException("GLB skeleton has no arm bones");
        }

        JsonObject skin = root.getAsJsonArray("skins").get(0).getAsJsonObject();
        JsonArray jointList = skin.getAsJsonArray("joints");
        int[] jointNodes = new int[jointList.size()];
        for (int index = 0; index < jointNodes.length; index++) {
            jointNodes[index] = jointList.get(index).getAsInt();
        }
        float[] inverseBind = readFloats(bin, views, accessors, skin.get("inverseBindMatrices").getAsInt());

        Map<String, Clip> clips = new HashMap<>();
        if (root.has("animations")) {
            JsonArray animations = root.getAsJsonArray("animations");
            for (int index = 0; index < animations.size(); index++) {
                Clip clip = readClip(bin, views, accessors, animations.get(index).getAsJsonObject());
                clips.put(clip.name, clip);
            }
        }

        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int index = 1; index < positions.length; index += 3) {
            minY = Math.min(minY, positions[index]);
            maxY = Math.max(maxY, positions[index]);
        }
        float scale = 2.0F / Math.max(0.001F, maxY - minY);
        int imageView = root.getAsJsonArray("images").get(0).getAsJsonObject().get("bufferView").getAsInt();
        byte[] png = viewBytes(bin, views.get(imageView).getAsJsonObject());
        byte[] vertexSide = seamLock
                ? lockWeights(joints, weights, children, jointNodes, names, rightArm, leftArm)
                : new byte[positions.length / 3];
        return new SkinnedGlb(positions, normals, uvs, indices, joints, weights, nodeCount, parents, children,
                restT, restR, jointNodes, inverseBind, leftArm, rightArm, leftForeArm, rightForeArm, spine, minY, scale, clips, png, vertexSide);
    }

    /**
     * Samples a clip when {@code clipName} matches one stored in the file. Punch and cock values are
     * 0..1 and rotate the Mixamo arms on top of the bind pose. Pass a null clip to hold the bind pose.
     */
    public void pose(String clipName, float time, float rightPunch, float leftPunch, float rightCock, float leftCock, float lean) {
        System.arraycopy(restT, 0, localT, 0, restT.length);
        System.arraycopy(restR, 0, localR, 0, restR.length);
        Clip clip = clipName == null ? null : clips.get(clipName);
        if (clip != null && clip.duration > 0.0F) {
            float loop = time % clip.duration;
            if (loop < 0.0F) {
                loop += clip.duration;
            }
            for (Track track : clip.tracks) {
                sample(track, loop);
            }
        }
        computeGlobals();
        if (clip == null) {
            if (spine >= 0 && lean != 0.0F) {
                leanSpine(lean);
                computeGlobals();
            }
            aim(rightArm, rightRestDir, -1.0F, rightPunch, rightCock);
            aim(leftArm, leftRestDir, 1.0F, leftPunch, leftCock);
            computeGlobals();
            straighten(rightForeArm, rightArm, rightPunch);
            straighten(leftForeArm, leftArm, leftPunch);
            computeGlobals();
        }
        skin();
    }

    /**
     * One fist at a time, aimed straight at the viewer. Only the upper arm turns, so the forearm stays rigid.
     */
    public void jab(float rightExtend, float leftExtend) {
        System.arraycopy(restT, 0, localT, 0, restT.length);
        System.arraycopy(restR, 0, localR, 0, restR.length);
        reach(rightArm, rightPunch, rightExtend);
        reach(leftArm, leftPunch, leftExtend);
        computeGlobals();
        skin();
    }

    /**
     * Parent-space aim used by the accepted preview. {@code extra} is applied before the bind rotation.
     */
    private void solveAim(int arm, float[] extra, float worldX, float worldY, float worldZ) {
        int shoulder = parents[arm];
        if (arm < 0 || shoulder < 0) {
            extra[3] = 1.0F;
            return;
        }
        quatRotate(restR, arm * 4, 0.0F, 1.0F, 0.0F, vec);
        float boneLength = length(vec[0], vec[1], vec[2]);
        float boneX = vec[0] / boneLength;
        float boneY = vec[1] / boneLength;
        float boneZ = vec[2] / boneLength;
        float directionLength = length(worldX, worldY, worldZ);
        worldX /= directionLength;
        worldY /= directionLength;
        worldZ /= directionLength;
        quatInv(globalR, shoulder * 4, qa, 0);
        quatRotate(qa, 0, worldX, worldY, worldZ, vec);
        float desiredLength = length(vec[0], vec[1], vec[2]);
        fromTo(boneX, boneY, boneZ, vec[0] / desiredLength, vec[1] / desiredLength, vec[2] / desiredLength, extra);
    }

    /** Keeps a chest vertex where it was in the bind pose, so the torso is not left open. */
    public void writeRest(int index, float[] position, float[] normal) {
        int source = index * 3;
        position[0] = restPositions[source] * scale;
        position[1] = (restPositions[source + 1] - minY) * scale;
        position[2] = restPositions[source + 2] * scale;
        normal[0] = restNormals[source];
        normal[1] = restNormals[source + 1];
        normal[2] = restNormals[source + 2];
    }

    /** Moves one rest vertex with the upper-arm matrix. Used for the shoulder ring only. */
    public void writeRigid(byte kind, int index, float[] position, float[] normal) {
        int joint = kind == RIGID_RIGHT ? rightArmJoint : leftArmJoint;
        int source = index * 3;
        if (joint < 0) {
            position[0] = posedPositions[source];
            position[1] = posedPositions[source + 1];
            position[2] = posedPositions[source + 2];
            normal[0] = posedNormals[source];
            normal[1] = posedNormals[source + 1];
            normal[2] = posedNormals[source + 2];
            return;
        }
        int matrixOffset = joint * 16;
        float px = restPositions[source];
        float py = restPositions[source + 1];
        float pz = restPositions[source + 2];
        float x = skinMatrices[matrixOffset] * px + skinMatrices[matrixOffset + 4] * py + skinMatrices[matrixOffset + 8] * pz + skinMatrices[matrixOffset + 12];
        float y = skinMatrices[matrixOffset + 1] * px + skinMatrices[matrixOffset + 5] * py + skinMatrices[matrixOffset + 9] * pz + skinMatrices[matrixOffset + 13];
        float z = skinMatrices[matrixOffset + 2] * px + skinMatrices[matrixOffset + 6] * py + skinMatrices[matrixOffset + 10] * pz + skinMatrices[matrixOffset + 14];
        position[0] = x * scale;
        position[1] = (y - minY) * scale;
        position[2] = z * scale;
        float rx = restNormals[source];
        float ry = restNormals[source + 1];
        float rz = restNormals[source + 2];
        float nx = skinMatrices[matrixOffset] * rx + skinMatrices[matrixOffset + 4] * ry + skinMatrices[matrixOffset + 8] * rz;
        float ny = skinMatrices[matrixOffset + 1] * rx + skinMatrices[matrixOffset + 5] * ry + skinMatrices[matrixOffset + 9] * rz;
        float nz = skinMatrices[matrixOffset + 2] * rx + skinMatrices[matrixOffset + 6] * ry + skinMatrices[matrixOffset + 10] * rz;
        float normalLength = length(nx, ny, nz);
        if (normalLength < 0.00001F) {
            normalLength = 1.0F;
        }
        normal[0] = nx / normalLength;
        normal[1] = ny / normalLength;
        normal[2] = nz / normalLength;
    }

    private static int jointOf(int[] jointNodes, int node) {
        for (int joint = 0; joint < jointNodes.length; joint++) {
            if (jointNodes[joint] == node) {
                return joint;
            }
        }
        return -1;
    }

    private static byte[] classifyTriangles(int[] indices, float[] restPositions, byte[] vertexSide) {
        byte[] kind = new byte[indices.length / 3];
        for (int triangle = 0; triangle < kind.length; triangle++) {
            int first = indices[triangle * 3];
            int second = indices[triangle * 3 + 1];
            int third = indices[triangle * 3 + 2];
            byte firstSide = vertexSide[first];
            byte secondSide = vertexSide[second];
            byte thirdSide = vertexSide[third];
            int armCount = (firstSide != 0 ? 1 : 0) + (secondSide != 0 ? 1 : 0) + (thirdSide != 0 ? 1 : 0);
            if (armCount == 0 || armCount == 3) {
                kind[triangle] = POSED;
                continue;
            }
            byte armSide = firstSide != 0 ? firstSide : (secondSide != 0 ? secondSide : thirdSide);
            boolean sameSide = (firstSide == 0 || firstSide == armSide)
                    && (secondSide == 0 || secondSide == armSide)
                    && (thirdSide == 0 || thirdSide == armSide);
            if (armCount == 2 && sameSide
                    && restPositions[first * 3 + 1] > 0.98F
                    && restPositions[second * 3 + 1] > 0.98F
                    && restPositions[third * 3 + 1] > 0.98F) {
                kind[triangle] = armSide == 1 ? RIGID_RIGHT : RIGID_LEFT;
            } else if (Math.min(restPositions[first * 3 + 1], Math.min(restPositions[second * 3 + 1], restPositions[third * 3 + 1])) >= 0.75F) {
                // The chest seam stays on the body. The lower seam is the sleeve and would hang off the cape.
                kind[triangle] = REST;
            } else {
                kind[triangle] = SKIP;
            }
        }
        return kind;
    }

    /**
     * Arm vertices follow only their arm. Vertices tied to the cape stay on the cape, so the coat cannot be pulled into a spike.
     * Returns 0 for the body, 1 for the right arm and 2 for the left arm.
     */
    private static byte[] lockWeights(int[] joints, float[] weights, int[][] children, int[] jointNodes, String[] names, int rightArm, int leftArm) {
        int[] nodeToJoint = new int[names.length];
        for (int node = 0; node < names.length; node++) {
            nodeToJoint[node] = -1;
        }
        for (int joint = 0; joint < jointNodes.length; joint++) {
            nodeToJoint[jointNodes[joint]] = joint;
        }
        boolean[] right = new boolean[jointNodes.length];
        boolean[] left = new boolean[jointNodes.length];
        boolean[] cape = new boolean[jointNodes.length];
        markJointSubtree(rightArm, children, nodeToJoint, right);
        markJointSubtree(leftArm, children, nodeToJoint, left);
        for (int node = 0; node < names.length; node++) {
            String name = names[node];
            if (name.endsWith("Bone_026") || name.endsWith("Bone_027") || name.endsWith("Bone_028") || name.endsWith("Bone_029")) {
                int joint = nodeToJoint[node];
                if (joint >= 0) {
                    cape[joint] = true;
                }
            }
        }
        int vertexCount = weights.length / 4;
        byte[] sideOf = new byte[vertexCount];
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int influence = vertex * 4;
            float onCape = 0.0F;
            for (int slot = 0; slot < 4; slot++) {
                if (cape[joints[influence + slot]]) {
                    onCape += weights[influence + slot];
                }
            }
            byte side = 0;
            if (onCape < 0.08F) {
                int primary = 0;
                float best = weights[influence];
                for (int slot = 1; slot < 4; slot++) {
                    if (weights[influence + slot] > best) {
                        best = weights[influence + slot];
                        primary = slot;
                    }
                }
                int bone = joints[influence + primary];
                if (right[bone]) {
                    side = 1;
                } else if (left[bone]) {
                    side = 2;
                }
            }
            sideOf[vertex] = side;
            if (side == 1) {
                keep(joints, weights, influence, right);
            } else if (side == 2) {
                keep(joints, weights, influence, left);
            } else if (onCape >= 0.08F) {
                keep(joints, weights, influence, cape);
            } else if (hasArmWeight(joints, weights, influence, right, left)) {
                dropArmWeights(joints, weights, influence, right, left);
            }
        }
        return sideOf;
    }

    private static void markJointSubtree(int node, int[][] children, int[] nodeToJoint, boolean[] marked) {
        if (node < 0) {
            return;
        }
        int joint = nodeToJoint[node];
        if (joint >= 0) {
            marked[joint] = true;
        }
        for (int child : children[node]) {
            markJointSubtree(child, children, nodeToJoint, marked);
        }
    }

    private static boolean hasArmWeight(int[] joints, float[] weights, int influence, boolean[] right, boolean[] left) {
        for (int slot = 0; slot < 4; slot++) {
            int joint = joints[influence + slot];
            if ((right[joint] || left[joint]) && weights[influence + slot] > 0.0001F) {
                return true;
            }
        }
        return false;
    }

    private static void keep(int[] joints, float[] weights, int influence, boolean[] allowed) {
        int[] keptJoint = new int[4];
        float[] keptWeight = new float[4];
        int count = 0;
        float total = 0.0F;
        for (int slot = 0; slot < 4; slot++) {
            int joint = joints[influence + slot];
            float weight = weights[influence + slot];
            if (allowed[joint] && weight > 0.00001F) {
                keptJoint[count] = joint;
                keptWeight[count] = weight;
                total += weight;
                count++;
            }
        }
        if (count == 0) {
            return;
        }
        for (int slot = 0; slot < 4; slot++) {
            if (slot < count) {
                joints[influence + slot] = keptJoint[slot];
                weights[influence + slot] = keptWeight[slot] / total;
            } else {
                joints[influence + slot] = keptJoint[0];
                weights[influence + slot] = 0.0F;
            }
        }
    }

    private static void dropArmWeights(int[] joints, float[] weights, int influence, boolean[] right, boolean[] left) {
        int[] keptJoint = new int[4];
        float[] keptWeight = new float[4];
        int count = 0;
        float total = 0.0F;
        for (int slot = 0; slot < 4; slot++) {
            int joint = joints[influence + slot];
            float weight = weights[influence + slot];
            if (!right[joint] && !left[joint] && weight > 0.00001F) {
                keptJoint[count] = joint;
                keptWeight[count] = weight;
                total += weight;
                count++;
            }
        }
        if (count == 0) {
            return;
        }
        for (int slot = 0; slot < 4; slot++) {
            if (slot < count) {
                joints[influence + slot] = keptJoint[slot];
                weights[influence + slot] = keptWeight[slot] / total;
            } else {
                joints[influence + slot] = keptJoint[0];
                weights[influence + slot] = 0.0F;
            }
        }
    }

    private int limbEnd(int forearm) {
        int best = -1;
        float bestLength = -1.0F;
        if (forearm < 0) {
            return -1;
        }
        for (int child : children[forearm]) {
            int offset = child * 3;
            float boneLength = length(restT[offset], restT[offset + 1], restT[offset + 2]);
            if (boneLength > bestLength) {
                bestLength = boneLength;
                best = child;
            }
        }
        return best;
    }

    /**
     * Two-bone reach. The stored quaternions are deltas on top of the bind pose, so a partial
     * extend bends the elbow on the way to the same fist.
     */
    private void solveJab(int arm, int forearm, int hand, float[] armExtra, float[] foreExtra,
                          float targetX, float targetY, float targetZ, float poleX, float poleY, float poleZ) {
        if (arm < 0 || forearm < 0 || hand < 0) {
            return;
        }
        float shoulderX = globalT[arm * 3];
        float shoulderY = globalT[arm * 3 + 1];
        float shoulderZ = globalT[arm * 3 + 2];
        float upperLength = length(globalT[forearm * 3] - shoulderX, globalT[forearm * 3 + 1] - shoulderY, globalT[forearm * 3 + 2] - shoulderZ);
        float foreLength = length(globalT[hand * 3] - globalT[forearm * 3], globalT[hand * 3 + 1] - globalT[forearm * 3 + 1], globalT[hand * 3 + 2] - globalT[forearm * 3 + 2]);
        float towardX = targetX - shoulderX;
        float towardY = targetY - shoulderY;
        float towardZ = targetZ - shoulderZ;
        float raw = length(towardX, towardY, towardZ);
        float reachDistance = raw;
        float minReach = Math.abs(upperLength - foreLength) + 0.01F;
        float maxReach = upperLength + foreLength - 0.01F;
        if (reachDistance < minReach) {
            reachDistance = minReach;
        } else if (reachDistance > maxReach) {
            reachDistance = maxReach;
        }
        float scale = reachDistance / raw;
        towardX *= scale;
        towardY *= scale;
        towardZ *= scale;
        float cosine = (upperLength * upperLength + reachDistance * reachDistance - foreLength * foreLength) / (2.0F * upperLength * reachDistance);
        cosine = Math.max(-1.0F, Math.min(1.0F, cosine));
        float angle = (float) Math.acos(cosine);
        float normalX = towardY * poleZ - towardZ * poleY;
        float normalY = towardZ * poleX - towardX * poleZ;
        float normalZ = towardX * poleY - towardY * poleX;
        float normalLength = length(normalX, normalY, normalZ);
        if (normalLength < 0.0001F) {
            normalX = 0.0F;
            normalY = towardZ;
            normalZ = -towardY;
            normalLength = length(normalX, normalY, normalZ);
        }
        normalX /= normalLength;
        normalY /= normalLength;
        normalZ /= normalLength;
        float best = -1.0E9F;
        float upperX = 0.0F;
        float upperY = 1.0F;
        float upperZ = 0.0F;
        float elbowX = shoulderX;
        float elbowY = shoulderY;
        float elbowZ = shoulderZ;
        for (int side = 0; side < 2; side++) {
            float signed = side == 0 ? angle : -angle;
            float[] turned = rodrigues(towardX, towardY, towardZ, normalX, normalY, normalZ, signed);
            float turnedLength = length(turned[0], turned[1], turned[2]);
            float dirX = turned[0] / turnedLength;
            float dirY = turned[1] / turnedLength;
            float dirZ = turned[2] / turnedLength;
            float jointX = shoulderX + dirX * upperLength;
            float jointY = shoulderY + dirY * upperLength;
            float jointZ = shoulderZ + dirZ * upperLength;
            float preference = (jointX - shoulderX - towardX * 0.5F) * poleX
                    + (jointY - shoulderY - towardY * 0.5F) * poleY
                    + (jointZ - shoulderZ - towardZ * 0.5F) * poleZ;
            if (preference > best) {
                best = preference;
                upperX = dirX;
                upperY = dirY;
                upperZ = dirZ;
                elbowX = jointX;
                elbowY = jointY;
                elbowZ = jointZ;
            }
        }
        float handX = shoulderX + towardX;
        float handY = shoulderY + towardY;
        float handZ = shoulderZ + towardZ;
        float foreX = handX - elbowX;
        float foreY = handY - elbowY;
        float foreZ = handZ - elbowZ;
        float foreDirLength = length(foreX, foreY, foreZ);
        foreX /= foreDirLength;
        foreY /= foreDirLength;
        foreZ /= foreDirLength;
        quatRotate(globalR, arm * 4, 0.0F, 1.0F, 0.0F, vec);
        float restUpperLength = length(vec[0], vec[1], vec[2]);
        float restUpperX = vec[0] / restUpperLength;
        float restUpperY = vec[1] / restUpperLength;
        float restUpperZ = vec[2] / restUpperLength;
        quatRotate(globalR, forearm * 4, 0.0F, 1.0F, 0.0F, vec);
        float restForeLength = length(vec[0], vec[1], vec[2]);
        float restForeX = vec[0] / restForeLength;
        float restForeY = vec[1] / restForeLength;
        float restForeZ = vec[2] / restForeLength;
        fromTo(restUpperX, restUpperY, restUpperZ, upperX, upperY, upperZ, qa);
        quatMul(qa[0], qa[1], qa[2], qa[3], globalR[arm * 4], globalR[arm * 4 + 1], globalR[arm * 4 + 2], globalR[arm * 4 + 3], qb, 0);
        normalizeQuat(qb, 0);
        quatInv(globalR, parents[arm] * 4, qa, 0);
        quatMul(qa[0], qa[1], qa[2], qa[3], qb[0], qb[1], qb[2], qb[3], qc, 0);
        normalizeQuat(qc, 0);
        quatInv(restR, arm * 4, qa, 0);
        quatMul(qc[0], qc[1], qc[2], qc[3], qa[0], qa[1], qa[2], qa[3], armExtra, 0);
        normalizeQuat(armExtra, 0);
        fromTo(restForeX, restForeY, restForeZ, foreX, foreY, foreZ, qa);
        quatMul(qa[0], qa[1], qa[2], qa[3], globalR[forearm * 4], globalR[forearm * 4 + 1], globalR[forearm * 4 + 2], globalR[forearm * 4 + 3], qa, 0);
        normalizeQuat(qa, 0);
        quatInv(qb, 0, qc, 0);
        quatMul(qc[0], qc[1], qc[2], qc[3], qa[0], qa[1], qa[2], qa[3], qc, 0);
        normalizeQuat(qc, 0);
        quatInv(restR, forearm * 4, qa, 0);
        quatMul(qc[0], qc[1], qc[2], qc[3], qa[0], qa[1], qa[2], qa[3], foreExtra, 0);
        normalizeQuat(foreExtra, 0);
    }

    private static float[] rodrigues(float x, float y, float z, float axisX, float axisY, float axisZ, float radians) {
        float cosine = (float) Math.cos(radians);
        float sine = (float) Math.sin(radians);
        float crossX = axisY * z - axisZ * y;
        float crossY = axisZ * x - axisX * z;
        float crossZ = axisX * y - axisY * x;
        float along = axisX * x + axisY * y + axisZ * z;
        float keep = 1.0F - cosine;
        return new float[] {
                x * cosine + crossX * sine + axisX * along * keep,
                y * cosine + crossY * sine + axisY * along * keep,
                z * cosine + crossZ * sine + axisZ * along * keep
        };
    }

    private void reach(int bone, float[] extra, float amount) {
        float reach = amount;
        if (bone < 0 || reach < 0.001F) {
            return;
        }
        if (reach > 1.0F) {
            reach = 1.0F;
        }
        float x = extra[0];
        float y = extra[1];
        float z = extra[2];
        float w = extra[3];
        float dot = w;
        if (dot < 0.0F) {
            x = -x;
            y = -y;
            z = -z;
            w = -w;
            dot = -dot;
        }
        float scaleFrom;
        float scaleTo;
        if (dot > 0.9995F) {
            scaleFrom = 1.0F - reach;
            scaleTo = reach;
        } else {
            float theta = (float) Math.acos(dot);
            float sine = (float) Math.sin(theta);
            scaleFrom = (float) Math.sin((1.0F - reach) * theta) / sine;
            scaleTo = (float) Math.sin(reach * theta) / sine;
        }
        int offset = bone * 4;
        quatMul(x * scaleTo, y * scaleTo, z * scaleTo, scaleFrom + w * scaleTo,
                restR[offset], restR[offset + 1], restR[offset + 2], restR[offset + 3], localR, offset);
        normalizeQuat(localR, offset);
    }

    private void swing(int bone, float axisX, float axisY, float axisZ, float degrees) {
        if (bone < 0 || Math.abs(degrees) < 0.05F) {
            return;
        }
        float half = (float) Math.toRadians(degrees) * 0.5F;
        float sine = (float) Math.sin(half);
        float cosine = (float) Math.cos(half);
        int offset = bone * 4;
        quatMul(axisX * sine, axisY * sine, axisZ * sine, cosine,
                restR[offset], restR[offset + 1], restR[offset + 2], restR[offset + 3], localR, offset);
        normalizeQuat(localR, offset);
    }

    private void sample(Track track, float time) {
        if (track.translationTimes != null) {
            sampleVec(track.translationTimes, track.translations, 3, time, localT, track.node * 3);
        }
        if (track.rotationTimes != null) {
            sampleQuat(track.rotationTimes, track.rotations, time, track.node * 4);
        }
    }

    private void sampleVec(float[] times, float[] values, int width, float time, float[] destination, int offset) {
        int last = times.length - 1;
        if (time <= times[0]) {
            System.arraycopy(values, 0, destination, offset, width);
            return;
        }
        if (time >= times[last]) {
            System.arraycopy(values, last * width, destination, offset, width);
            return;
        }
        int key = key(times, time);
        float span = times[key + 1] - times[key];
        float amount = span <= 0.00001F ? 0.0F : (time - times[key]) / span;
        int from = key * width;
        int to = (key + 1) * width;
        for (int component = 0; component < width; component++) {
            destination[offset + component] = values[from + component] + (values[to + component] - values[from + component]) * amount;
        }
    }

    private void sampleQuat(float[] times, float[] values, float time, int offset) {
        int last = times.length - 1;
        if (time <= times[0]) {
            System.arraycopy(values, 0, localR, offset, 4);
            return;
        }
        if (time >= times[last]) {
            System.arraycopy(values, last * 4, localR, offset, 4);
            return;
        }
        int key = key(times, time);
        float span = times[key + 1] - times[key];
        float amount = span <= 0.00001F ? 0.0F : (time - times[key]) / span;
        slerp(values, key * 4, (key + 1) * 4, amount, localR, offset);
    }

    private static int key(float[] times, float time) {
        for (int index = 0; index < times.length - 1; index++) {
            if (time < times[index + 1]) {
                return index;
            }
        }
        return times.length - 1;
    }

    private void leanSpine(float lean) {
        int parent = parents[spine];
        if (parent < 0) {
            return;
        }
        int parentOffset = parent * 4;
        int localOffset = spine * 4;
        quatMul(globalR[parentOffset], globalR[parentOffset + 1], globalR[parentOffset + 2], globalR[parentOffset + 3],
                localR[localOffset], localR[localOffset + 1], localR[localOffset + 2], localR[localOffset + 3], qa, 0);
        float half = lean * 0.5F;
        quatMul((float) Math.sin(half), 0.0F, 0.0F, (float) Math.cos(half), qa[0], qa[1], qa[2], qa[3], qb, 0);
        quatInv(globalR, parentOffset, qa, 0);
        quatMul(qa[0], qa[1], qa[2], qa[3], qb[0], qb[1], qb[2], qb[3], localR, localOffset);
        normalizeQuat(localR, localOffset);
    }

    private void aim(int arm, float[] restDirection, float side, float punch, float cock) {
        float punchWeight = clamp01(punch);
        float cockWeight = clamp01(cock) * (1.0F - punchWeight);
        if (punchWeight <= 0.0F && cockWeight <= 0.0F) {
            return;
        }
        float stay = 1.0F - punchWeight - cockWeight;
        float cockX = side * 0.15F;
        float cockY = -0.25F;
        float cockZ = -0.85F;
        float cockLength = length(cockX, cockY, cockZ);
        cockX /= cockLength;
        cockY /= cockLength;
        cockZ /= cockLength;
        float forwardX = side * 0.12F;
        float forwardY = 0.04F;
        float forwardZ = 1.0F;
        float forwardLength = length(forwardX, forwardY, forwardZ);
        forwardX /= forwardLength;
        forwardY /= forwardLength;
        forwardZ /= forwardLength;
        float desiredX = restDirection[0] * stay + cockX * cockWeight + forwardX * punchWeight;
        float desiredY = restDirection[1] * stay + cockY * cockWeight + forwardY * punchWeight;
        float desiredZ = restDirection[2] * stay + cockZ * cockWeight + forwardZ * punchWeight;
        float desiredLength = length(desiredX, desiredY, desiredZ);
        desiredX /= desiredLength;
        desiredY /= desiredLength;
        desiredZ /= desiredLength;

        int parent = parents[arm];
        int parentOffset = parent * 4;
        int localOffset = arm * 4;
        quatMul(globalR[parentOffset], globalR[parentOffset + 1], globalR[parentOffset + 2], globalR[parentOffset + 3],
                localR[localOffset], localR[localOffset + 1], localR[localOffset + 2], localR[localOffset + 3], qa, 0);
        normalizeQuat(qa, 0);
        quatRotate(qa, 0, 0.0F, 1.0F, 0.0F, vec);
        float carriedLength = length(vec[0], vec[1], vec[2]);
        fromTo(vec[0] / carriedLength, vec[1] / carriedLength, vec[2] / carriedLength, desiredX, desiredY, desiredZ, qb);
        quatMul(qb[0], qb[1], qb[2], qb[3], qa[0], qa[1], qa[2], qa[3], qc, 0);
        quatInv(globalR, parentOffset, qb, 0);
        quatMul(qb[0], qb[1], qb[2], qb[3], qc[0], qc[1], qc[2], qc[3], localR, localOffset);
        normalizeQuat(localR, localOffset);
    }

    /** Lines the forearm up with the upper arm so the fist reaches instead of staying bent. */
    private void straighten(int forearm, int arm, float amount) {
        float weight = clamp01(amount);
        if (forearm < 0 || arm < 0 || weight <= 0.0F) {
            return;
        }
        quatRotate(globalR, arm * 4, 0.0F, 1.0F, 0.0F, vec);
        float armLength = length(vec[0], vec[1], vec[2]);
        float targetX = vec[0] / armLength;
        float targetY = vec[1] / armLength;
        float targetZ = vec[2] / armLength;
        int parent = parents[forearm];
        int parentOffset = parent * 4;
        int localOffset = forearm * 4;
        quatMul(globalR[parentOffset], globalR[parentOffset + 1], globalR[parentOffset + 2], globalR[parentOffset + 3],
                localR[localOffset], localR[localOffset + 1], localR[localOffset + 2], localR[localOffset + 3], qa, 0);
        normalizeQuat(qa, 0);
        quatRotate(qa, 0, 0.0F, 1.0F, 0.0F, vec);
        float carriedLength = length(vec[0], vec[1], vec[2]);
        float carriedX = vec[0] / carriedLength;
        float carriedY = vec[1] / carriedLength;
        float carriedZ = vec[2] / carriedLength;
        float desiredX = carriedX + (targetX - carriedX) * weight;
        float desiredY = carriedY + (targetY - carriedY) * weight;
        float desiredZ = carriedZ + (targetZ - carriedZ) * weight;
        float desiredLength = length(desiredX, desiredY, desiredZ);
        fromTo(carriedX, carriedY, carriedZ, desiredX / desiredLength, desiredY / desiredLength, desiredZ / desiredLength, qb);
        quatMul(qb[0], qb[1], qb[2], qb[3], qa[0], qa[1], qa[2], qa[3], qc, 0);
        quatInv(globalR, parentOffset, qb, 0);
        quatMul(qb[0], qb[1], qb[2], qb[3], qc[0], qc[1], qc[2], qc[3], localR, localOffset);
        normalizeQuat(localR, localOffset);
    }

    private void boneDirection(int node, float[] destination) {
        quatRotate(globalR, node * 4, 0.0F, 1.0F, 0.0F, destination);
        float length = length(destination[0], destination[1], destination[2]);
        destination[0] /= length;
        destination[1] /= length;
        destination[2] /= length;
    }

    private void computeGlobals() {
        for (int node = 0; node < nodeCount; node++) {
            if (parents[node] < 0) {
                computeNode(node);
            }
        }
    }

    private void computeNode(int node) {
        int parent = parents[node];
        int rotation = node * 4;
        int translation = node * 3;
        if (parent < 0) {
            System.arraycopy(localR, rotation, globalR, rotation, 4);
            System.arraycopy(localT, translation, globalT, translation, 3);
        } else {
            int parentRotation = parent * 4;
            quatMul(globalR[parentRotation], globalR[parentRotation + 1], globalR[parentRotation + 2], globalR[parentRotation + 3],
                    localR[rotation], localR[rotation + 1], localR[rotation + 2], localR[rotation + 3], globalR, rotation);
            normalizeQuat(globalR, rotation);
            quatRotate(globalR, parentRotation, localT[translation], localT[translation + 1], localT[translation + 2], vec);
            int parentTranslation = parent * 3;
            globalT[translation] = globalT[parentTranslation] + vec[0];
            globalT[translation + 1] = globalT[parentTranslation + 1] + vec[1];
            globalT[translation + 2] = globalT[parentTranslation + 2] + vec[2];
        }
        for (int child : children[node]) {
            computeNode(child);
        }
    }

    private void skin() {
        for (int joint = 0; joint < jointNodes.length; joint++) {
            writeMatrix(jointNodes[joint], matrix, 0);
            multiply(matrix, 0, inverseBind, joint * 16, skinMatrices, joint * 16);
        }
        int count = restPositions.length / 3;
        for (int vertex = 0; vertex < count; vertex++) {
            int position = vertex * 3;
            int influence = vertex * 4;
            float x = 0.0F;
            float y = 0.0F;
            float z = 0.0F;
            float nx = 0.0F;
            float ny = 0.0F;
            float nz = 0.0F;
            float px = restPositions[position];
            float py = restPositions[position + 1];
            float pz = restPositions[position + 2];
            float rx = restNormals[position];
            float ry = restNormals[position + 1];
            float rz = restNormals[position + 2];
            for (int slot = 0; slot < 4; slot++) {
                float weight = weights[influence + slot];
                if (weight < 0.00001F) {
                    continue;
                }
                int matrixOffset = joints[influence + slot] * 16;
                x += weight * (skinMatrices[matrixOffset] * px + skinMatrices[matrixOffset + 4] * py + skinMatrices[matrixOffset + 8] * pz + skinMatrices[matrixOffset + 12]);
                y += weight * (skinMatrices[matrixOffset + 1] * px + skinMatrices[matrixOffset + 5] * py + skinMatrices[matrixOffset + 9] * pz + skinMatrices[matrixOffset + 13]);
                z += weight * (skinMatrices[matrixOffset + 2] * px + skinMatrices[matrixOffset + 6] * py + skinMatrices[matrixOffset + 10] * pz + skinMatrices[matrixOffset + 14]);
                nx += weight * (skinMatrices[matrixOffset] * rx + skinMatrices[matrixOffset + 4] * ry + skinMatrices[matrixOffset + 8] * rz);
                ny += weight * (skinMatrices[matrixOffset + 1] * rx + skinMatrices[matrixOffset + 5] * ry + skinMatrices[matrixOffset + 9] * rz);
                nz += weight * (skinMatrices[matrixOffset + 2] * rx + skinMatrices[matrixOffset + 6] * ry + skinMatrices[matrixOffset + 10] * rz);
            }
            posedPositions[position] = x * scale;
            posedPositions[position + 1] = (y - minY) * scale;
            posedPositions[position + 2] = z * scale;
            float normalLength = length(nx, ny, nz);
            if (normalLength < 0.00001F) {
                normalLength = 1.0F;
            }
            posedNormals[position] = nx / normalLength;
            posedNormals[position + 1] = ny / normalLength;
            posedNormals[position + 2] = nz / normalLength;
        }
    }

    private void writeMatrix(int node, float[] destination, int offset) {
        int rotation = node * 4;
        int translation = node * 3;
        float x = globalR[rotation];
        float y = globalR[rotation + 1];
        float z = globalR[rotation + 2];
        float w = globalR[rotation + 3];
        destination[offset] = 1.0F - 2.0F * (y * y + z * z);
        destination[offset + 1] = 2.0F * (x * y + w * z);
        destination[offset + 2] = 2.0F * (x * z - w * y);
        destination[offset + 3] = 0.0F;
        destination[offset + 4] = 2.0F * (x * y - w * z);
        destination[offset + 5] = 1.0F - 2.0F * (x * x + z * z);
        destination[offset + 6] = 2.0F * (y * z + w * x);
        destination[offset + 7] = 0.0F;
        destination[offset + 8] = 2.0F * (x * z + w * y);
        destination[offset + 9] = 2.0F * (y * z - w * x);
        destination[offset + 10] = 1.0F - 2.0F * (x * x + y * y);
        destination[offset + 11] = 0.0F;
        destination[offset + 12] = globalT[translation];
        destination[offset + 13] = globalT[translation + 1];
        destination[offset + 14] = globalT[translation + 2];
        destination[offset + 15] = 1.0F;
    }

    private static void multiply(float[] left, int leftOffset, float[] right, int rightOffset, float[] destination, int destinationOffset) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                destination[destinationOffset + column * 4 + row] =
                        left[leftOffset + row] * right[rightOffset + column * 4]
                                + left[leftOffset + 4 + row] * right[rightOffset + column * 4 + 1]
                                + left[leftOffset + 8 + row] * right[rightOffset + column * 4 + 2]
                                + left[leftOffset + 12 + row] * right[rightOffset + column * 4 + 3];
            }
        }
    }

    private static void quatMul(float ax, float ay, float az, float aw, float bx, float by, float bz, float bw, float[] destination, int offset) {
        destination[offset] = aw * bx + ax * bw + ay * bz - az * by;
        destination[offset + 1] = aw * by - ax * bz + ay * bw + az * bx;
        destination[offset + 2] = aw * bz + ax * by - ay * bx + az * bw;
        destination[offset + 3] = aw * bw - ax * bx - ay * by - az * bz;
    }

    private static void quatInv(float[] source, int sourceOffset, float[] destination, int offset) {
        destination[offset] = -source[sourceOffset];
        destination[offset + 1] = -source[sourceOffset + 1];
        destination[offset + 2] = -source[sourceOffset + 2];
        destination[offset + 3] = source[sourceOffset + 3];
    }

    private static void quatRotate(float[] quaternion, int offset, float x, float y, float z, float[] destination) {
        float qx = quaternion[offset];
        float qy = quaternion[offset + 1];
        float qz = quaternion[offset + 2];
        float qw = quaternion[offset + 3];
        float tx = 2.0F * (qy * z - qz * y);
        float ty = 2.0F * (qz * x - qx * z);
        float tz = 2.0F * (qx * y - qy * x);
        destination[0] = x + qw * tx + (qy * tz - qz * ty);
        destination[1] = y + qw * ty + (qz * tx - qx * tz);
        destination[2] = z + qw * tz + (qx * ty - qy * tx);
    }

    private void fromTo(float ax, float ay, float az, float bx, float by, float bz, float[] destination) {
        float crossX = ay * bz - az * by;
        float crossY = az * bx - ax * bz;
        float crossZ = ax * by - ay * bx;
        float dot = ax * bx + ay * by + az * bz;
        if (dot < -0.9999F) {
            destination[0] = 1.0F;
            destination[1] = 0.0F;
            destination[2] = 0.0F;
            destination[3] = 0.0F;
            return;
        }
        destination[0] = crossX;
        destination[1] = crossY;
        destination[2] = crossZ;
        destination[3] = 1.0F + dot;
        normalizeQuat(destination, 0);
    }

    private static void slerp(float[] values, int from, int to, float amount, float[] destination, int offset) {
        float ax = values[from];
        float ay = values[from + 1];
        float az = values[from + 2];
        float aw = values[from + 3];
        float bx = values[to];
        float by = values[to + 1];
        float bz = values[to + 2];
        float bw = values[to + 3];
        float dot = ax * bx + ay * by + az * bz + aw * bw;
        if (dot < 0.0F) {
            bx = -bx;
            by = -by;
            bz = -bz;
            bw = -bw;
            dot = -dot;
        }
        float scaleFrom;
        float scaleTo;
        if (dot > 0.9995F) {
            scaleFrom = 1.0F - amount;
            scaleTo = amount;
        } else {
            float theta = (float) Math.acos(dot);
            float sin = (float) Math.sin(theta);
            scaleFrom = (float) Math.sin((1.0F - amount) * theta) / sin;
            scaleTo = (float) Math.sin(amount * theta) / sin;
        }
        destination[offset] = ax * scaleFrom + bx * scaleTo;
        destination[offset + 1] = ay * scaleFrom + by * scaleTo;
        destination[offset + 2] = az * scaleFrom + bz * scaleTo;
        destination[offset + 3] = aw * scaleFrom + bw * scaleTo;
        normalizeQuat(destination, offset);
    }

    private static void normalizeQuat(float[] quaternion, int offset) {
        float length = length(quaternion[offset], quaternion[offset + 1], quaternion[offset + 2], quaternion[offset + 3]);
        if (length < 0.00001F) {
            quaternion[offset] = 0.0F;
            quaternion[offset + 1] = 0.0F;
            quaternion[offset + 2] = 0.0F;
            quaternion[offset + 3] = 1.0F;
            return;
        }
        quaternion[offset] /= length;
        quaternion[offset + 1] /= length;
        quaternion[offset + 2] /= length;
        quaternion[offset + 3] /= length;
    }

    private static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static float length(float x, float y, float z, float w) {
        return (float) Math.sqrt(x * x + y * y + z * z + w * w);
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static Clip readClip(byte[] bin, JsonArray views, JsonArray accessors, JsonObject animation) {
        JsonArray channelArray = animation.getAsJsonArray("channels");
        JsonArray samplerArray = animation.getAsJsonArray("samplers");
        Map<Integer, Track> tracks = new HashMap<>();
        float duration = 0.0F;
        for (int index = 0; index < channelArray.size(); index++) {
            JsonObject channel = channelArray.get(index).getAsJsonObject();
            JsonObject target = channel.getAsJsonObject("target");
            String path = target.get("path").getAsString();
            if (!path.equals("translation") && !path.equals("rotation")) {
                continue;
            }
            int node = target.get("node").getAsInt();
            JsonObject sampler = samplerArray.get(channel.get("sampler").getAsInt()).getAsJsonObject();
            float[] times = readFloats(bin, views, accessors, sampler.get("input").getAsInt());
            float[] values = readFloats(bin, views, accessors, sampler.get("output").getAsInt());
            if (times.length > 0) {
                duration = Math.max(duration, times[times.length - 1]);
            }
            Track track = tracks.get(node);
            if (track == null) {
                track = new Track(node);
                tracks.put(node, track);
            }
            if (path.equals("translation")) {
                track.translationTimes = times;
                track.translations = values;
            } else {
                track.rotationTimes = times;
                track.rotations = values;
            }
        }
        String name = animation.has("name") ? animation.get("name").getAsString() : "clip";
        return new Clip(name, duration, tracks.values().toArray(new Track[0]));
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
        ByteBuffer buffer = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN);
        buffer.position(start);
        return buffer;
    }

    private static float[] readFloats(byte[] bin, JsonArray views, JsonArray accessors, int accessorIndex) {
        JsonObject accessor = accessors.get(accessorIndex).getAsJsonObject();
        int components = components(accessor.get("type").getAsString());
        int count = accessor.get("count").getAsInt() * components;
        ByteBuffer buffer = viewBuffer(bin, views, accessor);
        float[] values = new float[count];
        for (int index = 0; index < count; index++) {
            values[index] = buffer.getFloat();
        }
        return values;
    }

    private static int[] readUnsigned(byte[] bin, JsonArray views, JsonArray accessors, int accessorIndex, int components) {
        JsonObject accessor = accessors.get(accessorIndex).getAsJsonObject();
        int count = accessor.get("count").getAsInt() * components;
        ByteBuffer buffer = viewBuffer(bin, views, accessor);
        int component = accessor.get("componentType").getAsInt();
        int[] values = new int[count];
        for (int index = 0; index < count; index++) {
            if (component == 5121) {
                values[index] = buffer.get() & 0xFF;
            } else if (component == 5123) {
                values[index] = buffer.getShort() & 0xFFFF;
            } else {
                values[index] = buffer.getInt();
            }
        }
        return values;
    }

    private static int components(String type) {
        switch (type) {
            case "SCALAR":
                return 1;
            case "VEC2":
                return 2;
            case "VEC3":
                return 3;
            case "VEC4":
                return 4;
            case "MAT4":
                return 16;
            default:
                throw new IllegalArgumentException(type);
        }
    }

    public static SkinnedGlb read(byte[] bytes) throws IOException {
        return read(new ByteArrayInputStream(bytes));
    }

    private static final class Clip {
        final String name;
        final float duration;
        final Track[] tracks;

        Clip(String name, float duration, Track[] tracks) {
            this.name = name;
            this.duration = duration;
            this.tracks = tracks;
        }
    }

    private static final class Track {
        final int node;
        float[] translationTimes;
        float[] translations;
        float[] rotationTimes;
        float[] rotations;

        Track(int node) {
            this.node = node;
        }
    }

}
