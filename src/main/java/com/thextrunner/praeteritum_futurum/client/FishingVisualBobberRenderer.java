package com.thextrunner.praeteritum_futurum.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thextrunner.praeteritum_futurum.entity.FishingVisualBobberEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Renders the Fishing Module's visual bobber and its tether to the machine. */
public class FishingVisualBobberRenderer extends EntityRenderer<FishingVisualBobberEntity> {
    private static final int TETHER_SEGMENTS = 16;
    private static final float TETHER_SAG = 0.2F;
    private static final float TETHER_BOBBER_OFFSET = 3.0F / 16.0F;
    private static final int TETHER_COLOR = 0xFF000000;
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(TEXTURE);

    /** Creates the renderer with the active entity-rendering context.
     *
     * @param context rendering services supplied by Minecraft
     */
    public FishingVisualBobberRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** Renders the bobber when either it or its machine tether intersects the view frustum.
     *
     * @param entity visual bobber being tested
     * @param frustum current camera view frustum
     * @param cameraX camera x-coordinate
     * @param cameraY camera y-coordinate
     * @param cameraZ camera z-coordinate
     * @return whether the bobber or its tether should be rendered
     */
    @Override
    public boolean shouldRender(FishingVisualBobberEntity entity, Frustum frustum,
                                double cameraX, double cameraY, double cameraZ) {
        if (super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ)) {
            return true;
        }
        if (!entity.shouldRender(cameraX, cameraY, cameraZ)) {
            return false;
        }

        // Performance: keep vanilla distance culling and only test tether bounds when the bobber itself is culled.
        return frustum.isVisible(getTetherBounds(entity));
    }

    /** Builds a culling bound that encloses the bobber-to-machine tether and its sag.
     *
     * @param entity visual bobber whose tether bounds are needed
     * @return axis-aligned bounds around the tether
     */
    private static AABB getTetherBounds(FishingVisualBobberEntity entity) {
        BlockPos machinePos = entity.getMachinePos();
        double machineX = machinePos.getX() + 0.5D;
        double machineY = machinePos.getY() + 0.5D;
        double machineZ = machinePos.getZ() + 0.5D;
        double bobberX = entity.getX();
        double bobberY = entity.getY() + TETHER_BOBBER_OFFSET;
        double bobberZ = entity.getZ();

        return new AABB(machineX, machineY, machineZ, bobberX, bobberY, bobberZ).inflate(TETHER_SAG + 0.05D);
    }

    /** Draws the tether and camera-facing fishing-hook sprite.
     *
     * @param entity visual bobber to render
     * @param entityYaw interpolated entity yaw
     * @param partialTick partial tick used for interpolated positions
     * @param poseStack render transform stack
     * @param buffer render buffers
     * @param packedLight packed light value for the sprite
     */
    @Override
    public void render(FishingVisualBobberEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        renderTether(entity, partialTick, poseStack, buffer);

        poseStack.pushPose();
        poseStack.scale(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());

        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vertices = buffer.getBuffer(RENDER_TYPE);
        vertex(vertices, pose, packedLight, -0.5F, -0.5F, 0.0F, 1.0F);
        vertex(vertices, pose, packedLight, 0.5F, -0.5F, 1.0F, 1.0F);
        vertex(vertices, pose, packedLight, 0.5F, 0.5F, 1.0F, 0.0F);
        vertex(vertices, pose, packedLight, -0.5F, 0.5F, 0.0F, 0.0F);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /** Emits the tether as line segments from the machine center to the interpolated bobber.
     *
     * @param entity visual bobber whose tether is drawn
     * @param partialTick partial tick used to interpolate the bobber position
     * @param poseStack render transform stack in entity-relative coordinates
     * @param buffer render buffers receiving the line vertices
     */
    private static void renderTether(FishingVisualBobberEntity entity, float partialTick,
                                     PoseStack poseStack, MultiBufferSource buffer) {
        BlockPos machinePos = entity.getMachinePos();
        double bobberX = Mth.lerp(partialTick, entity.xo, entity.getX());
        double bobberY = Mth.lerp(partialTick, entity.yo, entity.getY());
        double bobberZ = Mth.lerp(partialTick, entity.zo, entity.getZ());
        float startX = (float) (machinePos.getX() + 0.5D - bobberX);
        float startY = (float) (machinePos.getY() + 0.5D - bobberY);
        float startZ = (float) (machinePos.getZ() + 0.5D - bobberZ);
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vertices = buffer.getBuffer(RenderType.lines());

        for (int segment = 0; segment < TETHER_SEGMENTS; segment++) {
            float startFraction = segment / (float) TETHER_SEGMENTS;
            float endFraction = (segment + 1) / (float) TETHER_SEGMENTS;
            addTetherSegment(vertices, pose, startX, startY, startZ, startFraction, endFraction);
        }
    }

    /** Emits one line segment at the requested fractions along the curved tether.
     *
     * @param vertices buffer receiving the line vertices
     * @param pose current transform
     * @param startX machine-to-bobber x displacement
     * @param startY machine-to-bobber y displacement
     * @param startZ machine-to-bobber z displacement
     * @param startFraction segment start along the tether, from zero to one
     * @param endFraction segment end along the tether, from zero to one
     */
    private static void addTetherSegment(VertexConsumer vertices, PoseStack.Pose pose,
                                         float startX, float startY, float startZ,
                                         float startFraction, float endFraction) {
        float startXAtFraction = startX * (1.0F - startFraction);
        float startYAtFraction = tetherY(startY, startFraction);
        float startZAtFraction = startZ * (1.0F - startFraction);
        float endXAtFraction = startX * (1.0F - endFraction);
        float endYAtFraction = tetherY(startY, endFraction);
        float endZAtFraction = startZ * (1.0F - endFraction);
        float normalX = endXAtFraction - startXAtFraction;
        float normalY = endYAtFraction - startYAtFraction;
        float normalZ = endZAtFraction - startZAtFraction;
        float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length > 0.0F) {
            normalX /= length;
            normalY /= length;
            normalZ /= length;
        }

        vertices.addVertex(pose, startXAtFraction, startYAtFraction, startZAtFraction)
                .setColor(TETHER_COLOR)
                .setNormal(pose, normalX, normalY, normalZ);
        vertices.addVertex(pose, endXAtFraction, endYAtFraction, endZAtFraction)
                .setColor(TETHER_COLOR)
                .setNormal(pose, normalX, normalY, normalZ);
    }

    /** Computes the tether's vertical coordinate with its configured sag profile.
     *
     * @param startY machine-to-bobber vertical displacement
     * @param fraction position along the tether, from zero to one
     * @return vertical coordinate at that fraction
     */
    private static float tetherY(float startY, float fraction) {
        return startY * (1.0F - fraction) + TETHER_BOBBER_OFFSET * fraction
                - TETHER_SAG * 4.0F * fraction * (1.0F - fraction);
    }

    /** Returns the vanilla fishing-hook texture used for the visual bobber.
     *
     * @param entity visual bobber being rendered
     * @return fishing-hook texture location
     */
    @Override
    public ResourceLocation getTextureLocation(FishingVisualBobberEntity entity) {
        return TEXTURE;
    }

    /** Emits one textured quad vertex for the camera-facing hook sprite.
     *
     * @param vertices buffer receiving the vertex
     * @param pose current render transform
     * @param packedLight packed light value
     * @param x vertex x-coordinate
     * @param y vertex y-coordinate
     * @param u horizontal texture coordinate
     * @param v vertical texture coordinate
     */
    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, int packedLight,
                               float x, float y, float u, float v) {
        vertices.addVertex(pose, x, y, 0.0F)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}