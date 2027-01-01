package com.thextrunner.praeteritum_futurum.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Renders configured item previews as translucent icons without fading their stack decorations. */
public final class GhostItemRenderer {
    /** Alpha applied to ghost item previews. */
    public static final float OPACITY = 0.6F;

    /** Prevents construction of this static rendering utility. */
    private GhostItemRenderer() {}

    /**
     * Draws the stack's baked GUI model with {@link #OPACITY} alpha, retaining model layers and tinting.
     * The preview is rendered above ordinary GUI contents and does not draw count or durability decorations.
     *
     * @param graphics GUI graphics used for drawing
     * @param stack item to preview
     * @param x left coordinate of the 16-pixel icon
     * @param y top coordinate of the 16-pixel icon
     */
    public static void renderItem(GuiGraphics graphics, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;

        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer itemRenderer = minecraft.getItemRenderer();
        BakedModel model = itemRenderer.getModel(stack, minecraft.level, null, 0);
        Map<RenderType, RenderType> translucentRenderTypes = createTranslucentRenderTypes(stack, model);
        MultiBufferSource translucentBuffers = renderType -> {
            RenderType translucentRenderType = translucentRenderTypes.get(renderType);
            VertexConsumer consumer = graphics.bufferSource().getBuffer(
                    translucentRenderType == null ? renderType : translucentRenderType);
            return translucentRenderType == null ? consumer : new OpacityVertexConsumer(consumer);
        };

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 8.0F, y + 8.0F, 150.0F);
        pose.scale(16.0F, -16.0F, 16.0F);
        boolean usesFlatLighting = !model.usesBlockLight();
        if (usesFlatLighting) Lighting.setupForFlatItems();
        try {
            itemRenderer.render(stack, ItemDisplayContext.GUI, false, pose, translucentBuffers,
                    15728880, OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
        } finally {
            if (usesFlatLighting) Lighting.setupFor3DItems();
            pose.popPose();
        }
    }

    /** Draws a translucent model preview followed by normally opaque stack decorations.
     *
     * @param graphics GUI graphics used for drawing
     * @param font font used for count and durability decorations
     * @param stack item to preview
     * @param x left coordinate of the icon
     * @param y top coordinate of the icon
     */
    public static void renderItemWithDecorations(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        renderItem(graphics, stack, x, y);
        graphics.renderItemDecorations(font, stack, x, y);
    }

    /**
     * Runs a GUI draw operation with the shared ghost-preview opacity and restores the previous shader color.
     * Flushes pending GUI buffers at both boundaries so the alpha does not affect neighboring widgets.
     *
     * @param graphics GUI graphics whose pending buffers and color are managed
     * @param render drawing operation to run at ghost opacity
     */
    public static void renderWithOpacity(GuiGraphics graphics, Runnable render) {
        float[] previousShaderColor = RenderSystem.getShaderColor().clone();
        graphics.flush();
        graphics.setColor(1.0F, 1.0F, 1.0F, OPACITY);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, OPACITY);
        try {
            render.run();
        } finally {
            graphics.flush();
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShaderColor(previousShaderColor[0], previousShaderColor[1],
                    previousShaderColor[2], previousShaderColor[3]);
        }
    }

    /**
     * Maps each baked-model render layer to a translucent layer using that model pass's particle atlas.
     *
     * @param stack item whose model passes are being rendered
     * @param model baked model selected for the item
     * @return render-layer replacements used by the translucent preview buffer
     */
    private static Map<RenderType, RenderType> createTranslucentRenderTypes(ItemStack stack, BakedModel model) {
        Map<RenderType, RenderType> renderTypes = new HashMap<>();
        for (boolean shouldCull : new boolean[]{true, false}) {
            for (BakedModel renderPass : model.getRenderPasses(stack, shouldCull)) {
                RenderType translucentType = RenderType.itemEntityTranslucentCull(
                        renderPass.getParticleIcon().atlasLocation());
                for (RenderType renderType : renderPass.getRenderTypes(stack, shouldCull)) {
                    renderTypes.put(renderType, translucentType);
                }
            }
        }
        return renderTypes;
    }

    /** Applies the ghost-preview opacity to vertex colors while forwarding vertex data. */
    private static final class OpacityVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;

        /** Wraps the buffer that receives the original vertex data.
         *
         * @param delegate underlying vertex consumer
         */
        private OpacityVertexConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        /** Forwards a vertex position and returns this color-transforming consumer. */
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        /** Forwards color channels while scaling alpha by the ghost-preview opacity. */
        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, Math.round(alpha * OPACITY));
            return this;
        }

        /** Forwards the primary texture coordinates. */
        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        /** Forwards the packed overlay coordinates. */
        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        /** Forwards the packed light coordinates. */
        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        /** Forwards the vertex normal. */
        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}