package com.borrowedlives.client;

import org.jspecify.annotations.Nullable;

import com.borrowedlives.altar.AltarBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Shows the soul resting on an altar, slowly turning and bobbing above it. */
public class AltarRenderer implements BlockEntityRenderer<AltarBlockEntity, AltarRenderer.State> {
    public static class State extends BlockEntityRenderState {
        final ItemStackRenderState soul = new ItemStackRenderState();
        float time;
    }

    private final ItemModelResolver itemModelResolver;

    public AltarRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AltarBlockEntity altar, State state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(altar, state, partialTicks, cameraPosition, breakProgress);
        Level level = altar.getLevel();
        state.time = level == null ? 0 : level.getGameTime() + partialTicks;
        itemModelResolver.updateForTopItem(state.soul, altar.getSoul(), ItemDisplayContext.GROUND, level, null, 0);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.soul.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5, 1.1 + Math.sin(state.time / 10.0) * 0.05, 0.5);
        poseStack.rotateDegrees(Axis.YP, state.time * 2.0F);
        poseStack.scale(0.75F, 0.75F, 0.75F);
        state.soul.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }
}
