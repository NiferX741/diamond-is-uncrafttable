package io.github.halffocused.diamond_is_uncraftable.client.entity.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.capability.Stand;
import io.github.halffocused.diamond_is_uncraftable.client.model.SkinnedGlb;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.StarPlatinumEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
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
 * Star Platinum is a Mixamo mesh. Combat plays the Punch Combo clip stored in the file.
 * Every other pose holds the first frame of that clip, which is the fighting stance.
 */
public class StarPlatinumRenderer extends EntityRenderer<StarPlatinumEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "models/star_platinum.glb");
    private static final ResourceLocation FALLBACK = new ResourceLocation(DiamondIsUncraftable.MOD_ID, "textures/stands/the_world.png");
    private static final String PUNCH = "Punch_Combo_1";

    private static SkinnedGlb mesh;
    private static ResourceLocation texture;
    private static boolean failed;

    private static int posedEntity = Integer.MIN_VALUE;
    private static String posedAnimation = "";
    private static float posedStart;

    public StarPlatinumRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(StarPlatinumEntity entity, float entityYaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int packedLight) {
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
        int red = 255;
        int green = 255;
        int blue = 255;
        if (isRequiem(entity)) {
            red = 196;
            green = 214;
            blue = 255;
        }
        int[] indices = mesh.indices;
        for (int triangle = 0; triangle < indices.length; triangle += 3) {
            putVertex(consumer, last, indices[triangle], overlay, packedLight, red, green, blue);
            putVertex(consumer, last, indices[triangle + 1], overlay, packedLight, red, green, blue);
            putVertex(consumer, last, indices[triangle + 2], overlay, packedLight, red, green, blue);
            putVertex(consumer, last, indices[triangle + 2], overlay, packedLight, red, green, blue);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTicks, pose, buffer, packedLight);
    }

    private static boolean isRequiem(StarPlatinumEntity entity) {
        Player master = entity.getMaster();
        return master != null && Stand.getCapabilityFromPlayer(master).isRequiem();
    }

    private static void putVertex(VertexConsumer consumer, PoseStack.Pose pose, int index, int overlay, int packedLight, int red, int green, int blue) {
        int uv = index * 2;
        int position = index * 3;
        consumer.vertex(pose.pose(), mesh.posedPositions[position], mesh.posedPositions[position + 1], mesh.posedPositions[position + 2])
                .color(red, green, blue, 255)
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
            texture = Minecraft.getInstance().getTextureManager().register("star_platinum", dynamic);
            return true;
        } catch (IOException | RuntimeException exception) {
            mesh = null;
            texture = null;
            failed = true;
            return false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(StarPlatinumEntity entity) {
        return texture == null ? FALLBACK : texture;
    }
}
