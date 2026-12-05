package io.github.halffocused.diamond_is_uncraftable.client.entity.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.client.model.SkinnedGlb;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.WhitesnakeEntity;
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
 * Whitesnake is a Mixamo mesh. Combat plays Punch Combo.
 * Idle and movement hold the first frame of that clip, the fighting stance.
 */
public class WhitesnakeRenderer extends EntityRenderer<WhitesnakeEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "models/whitesnake.glb");
    private static final ResourceLocation FALLBACK = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "textures/stands/the_world.png");
    private static final String PUNCH = "Punch_Combo_1";

    private static SkinnedGlb mesh;
    private static ResourceLocation texture;
    private static boolean failed;

    private static int posedEntity = Integer.MIN_VALUE;
    private static String posedAnimation = "";
    private static float posedStart;

    public WhitesnakeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(WhitesnakeEntity entity, float entityYaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int packedLight) {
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
        boolean punching = animation.equals("jab") || animation.equals("MUDA");
        mesh.pose(PUNCH, punching ? seconds : 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);

        pose.pushPose();
        float yaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        pose.mulPose(Vector3f.YP.rotationDegrees(-yaw));
        if (!punching) {
            pose.translate(0.0D, Mth.sin(now * 0.16F) * 0.035D, 0.0D);
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.entitySolid(texture));
        PoseStack.Pose last = pose.last();
        int overlay = OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(false));
        int[] indices = mesh.indices;
        for (int triangle = 0; triangle < indices.length; triangle += 3) {
            putVertex(consumer, last, indices[triangle], overlay, packedLight);
            putVertex(consumer, last, indices[triangle + 1], overlay, packedLight);
            putVertex(consumer, last, indices[triangle + 2], overlay, packedLight);
            putVertex(consumer, last, indices[triangle + 2], overlay, packedLight);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTicks, pose, buffer, packedLight);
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
            mesh = SkinnedGlb.read(stream, false);
            DynamicTexture dynamic = new DynamicTexture(NativeImage.read(new ByteArrayInputStream(mesh.png)));
            texture = Minecraft.getInstance().getTextureManager().register("whitesnake", dynamic);
            return true;
        } catch (IOException | RuntimeException exception) {
            mesh = null;
            texture = null;
            failed = true;
            return false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(WhitesnakeEntity entity) {
        return texture == null ? FALLBACK : texture;
    }
}
