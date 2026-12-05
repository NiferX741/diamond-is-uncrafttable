package io.github.halffocused.diamond_is_uncraftable.client.entity.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.client.model.SkinnedGlb;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.PurpleHazeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Draws the Mixamo skeleton in its hover pose. The walk clip is never played.
 * One fist at a time. The arm stays rigid, the cape stays put, and the shoulder ring follows the fist.
 */
public class PurpleHazeRenderer extends EntityRenderer<PurpleHazeEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "models/purple_haze.glb");
    private static final ResourceLocation FALLBACK = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "textures/stands/the_world.png");

    private static SkinnedGlb mesh;
    private static ResourceLocation texture;
    private static boolean failed;

    private static String posedAnimation = "";
    private static int posedEntity = Integer.MIN_VALUE;
    private static float posedStart;

    public PurpleHazeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(PurpleHazeEntity entity, float entityYaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int packedLight) {
        if (!ensureLoaded() || mesh == null || texture == null) {
            return;
        }
        String animation = entity.currentAnimation == null ? "idle" : entity.currentAnimation;
        float now = entity.tickCount + partialTicks;
        if (entity.getId() != posedEntity || !animation.equals(posedAnimation)) {
            posedEntity = entity.getId();
            posedAnimation = animation;
            posedStart = now;
        }
        float seconds = (now - posedStart) / 20.0F;
        float lunge = 0.0F;
        float bob = 0.0F;
        if ("jab".equals(animation)) {
            float time = entity.animationLooping ? seconds % 1.08333F : Math.min(seconds, 1.08333F);
            float rightExtend = smooth(0.12F, 0.26F, time) * (1.0F - smooth(0.40F, 0.52F, time));
            float leftExtend = smooth(0.42F, 0.54F, time) * (1.0F - smooth(0.74F, 0.92F, time));
            mesh.jab(rightExtend, leftExtend);
            lunge = 0.18F * Math.max(rightExtend, leftExtend);
        } else if ("MUDA".equals(animation)) {
            float time = entity.animationLooping ? seconds % 6.58333F : Math.min(seconds, 6.58333F);
            if (time < 0.5F) {
                float wind = smooth(0.05F, 0.40F, time);
                mesh.jab(wind * 0.6F, wind * 0.6F);
                lunge = 0.05F * wind;
            } else {
                float right = barrage(time, 0.5833F);
                float left = barrage(time, 0.6667F);
                mesh.jab(right, left);
                lunge = 0.10F + 0.06F * Math.max(right, left);
            }
        } else {
            mesh.pose(null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            bob = Mth.sin(now * 0.16F) * 0.035F;
        }

        pose.pushPose();
        float yaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        pose.mulPose(Vector3f.YP.rotationDegrees(-yaw));
        pose.translate(0.0D, bob, lunge);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entitySolid(texture));
        PoseStack.Pose last = pose.last();
        int overlay = OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(false));
        int[] indices = mesh.indices;
        for (int triangle = 0; triangle < indices.length; triangle += 3) {
            byte kind = mesh.triangleKind[triangle / 3];
            if (kind == SkinnedGlb.SKIP) {
                continue;
            }
            putCorner(consumer, last, indices[triangle], kind, overlay, packedLight);
            putCorner(consumer, last, indices[triangle + 1], kind, overlay, packedLight);
            putCorner(consumer, last, indices[triangle + 2], kind, overlay, packedLight);
            putCorner(consumer, last, indices[triangle + 2], kind, overlay, packedLight);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTicks, pose, buffer, packedLight);
    }

    private static float barrage(float time, float first) {
        float period = 0.1667F;
        float local = (time - first) % period;
        if (local < 0.0F) {
            local += period;
        }
        return spike(local, 0.0F, 0.07F);
    }

    private static float spike(float time, float center, float width) {
        float distance = Math.abs(time - center);
        if (distance >= width) {
            return 0.0F;
        }
        float faded = 1.0F - distance / width;
        return faded * faded * (3.0F - 2.0F * faded);
    }

    private static float smooth(float edge0, float edge1, float value) {
        float faded = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return faded * faded * (3.0F - 2.0F * faded);
    }

    private static final float[] rigidPosition = new float[3];
    private static final float[] rigidNormal = new float[3];

    private static void putCorner(VertexConsumer consumer, PoseStack.Pose pose, int index, byte kind, int overlay, int packedLight) {
        if (kind == SkinnedGlb.POSED) {
            putVertex(consumer, pose, index, overlay, packedLight);
            return;
        }
        if (kind == SkinnedGlb.REST) {
            mesh.writeRest(index, rigidPosition, rigidNormal);
        } else {
            mesh.writeRigid(kind, index, rigidPosition, rigidNormal);
        }
        int uv = index * 2;
        consumer.vertex(pose.pose(), rigidPosition[0], rigidPosition[1], rigidPosition[2])
                .color(255, 255, 255, 255)
                .uv(mesh.uvs[uv], mesh.uvs[uv + 1])
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(pose.normal(), rigidNormal[0], rigidNormal[1], rigidNormal[2])
                .endVertex();
    }

    private static void putVertex(VertexConsumer consumer, PoseStack.Pose pose, int index, int overlay, int packedLight) {
        int uv = index * 2;
        int position = index * 3;
        consumer.vertex(pose.pose(), mesh.posedPositions[position], mesh.posedPositions[position + 1], mesh.posedPositions[position + 2])
                .color(255, 255, 255, 255)
                .uv(mesh.uvs[uv], mesh.uvs[uv + 1])
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(pose.normal(), mesh.posedNormals[position], mesh.posedNormals[position + 1], mesh.posedNormals[position + 2])
                .endVertex();
    }

    private static boolean ensureLoaded() {
        if (mesh != null || failed) {
            return mesh != null;
        }
        try (InputStream stream = Minecraft.getInstance().getResourceManager().getResource(MODEL).getInputStream()) {
            mesh = SkinnedGlb.read(stream);
            DynamicTexture dynamic = new DynamicTexture(NativeImage.read(new ByteArrayInputStream(mesh.png)));
            texture = Minecraft.getInstance().getTextureManager().register("purple_haze", dynamic);
            return true;
        } catch (IOException | RuntimeException exception) {
            mesh = null;
            texture = null;
            failed = true;
            return false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(PurpleHazeEntity entity) {
        return texture == null ? FALLBACK : texture;
    }
}
