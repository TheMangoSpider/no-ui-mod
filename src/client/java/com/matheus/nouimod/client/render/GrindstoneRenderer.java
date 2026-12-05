package com.matheus.nouimod.client.render;

import com.matheus.nouimod.grindstone.GrindstoneBlockEntity;
import com.matheus.nouimod.grindstone.GrindstoneLayout;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a grindstone's 2 items flat on whichever part of it faces you: the grey wheel or, from
 * the sides, the wooden pivot and leg (see {@link GrindstoneLayout}). The one you're looking at
 * pops out a little. Vanilla draws the grindstone itself; this only adds the items.
 */
public class GrindstoneRenderer implements BlockEntityRenderer<GrindstoneBlockEntity, GrindstoneRenderer.State> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	private static final float HOVERED_GROWTH = 1.0F * PX;
	private static final float HOVERED_OUT = 0.75F * PX;

	public static class State extends BlockEntityRenderState {
		public final ItemStackRenderState[] items = {new ItemStackRenderState(), new ItemStackRenderState()};
		public GrindstoneLayout.Spot @Nullable [] spots;
		public int hoveredSlot = -1;
	}

	private final ItemModelResolver itemModelResolver;

	public GrindstoneRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final GrindstoneBlockEntity grindstone, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(grindstone, state, partialTicks, cameraPosition, breakProgress);
		Level level = grindstone.getLevel();
		LocalPlayer player = Minecraft.getInstance().player;
		state.spots = null;
		state.hoveredSlot = -1;
		if (level == null || player == null || grindstone.items().isEmpty()) {
			return;
		}
		BlockPos pos = grindstone.getBlockPos();
		Vec3 eye = player.getEyePosition(partialTicks);
		state.spots = GrindstoneLayout.spots(grindstone.getBlockState(), pos, eye);
		int seed = (int) pos.asLong();
		for (int slot = 0; slot < GrindstoneLayout.SLOTS; slot++) {
			this.itemModelResolver.updateForTopItem(state.items[slot], grindstone.items().getItem(slot), ItemDisplayContext.FIXED, level, null, seed + slot);
		}
		HitResult hit = Minecraft.getInstance().hitResult;
		if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)) {
			state.hoveredSlot = GrindstoneLayout.lookedAt(state.spots, eye, player.getViewVector(partialTicks), player.blockInteractionRange() + 1.0, grindstone.items());
		}
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.spots == null) {
			return;
		}
		Vec3 corner = Vec3.atLowerCornerOf(state.blockPos);
		for (int slot = 0; slot < GrindstoneLayout.SLOTS; slot++) {
			ItemStackRenderState item = state.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			GrindstoneLayout.Spot spot = state.spots[slot];
			boolean hovered = slot == state.hoveredSlot;
			float size = spot.size() + (hovered ? HOVERED_GROWTH : 0.0F);
			Vec3 at = spot.centre().subtract(corner);
			poseStack.pushPose();
			poseStack.translate(at.x, at.y, at.z);
			// x = the item's right, y = its top, z = the way it faces.
			poseStack.mulPose(new Matrix4f().set(new Matrix3f(unit(spot.right()), unit(spot.up()), unit(spot.front()))));
			// Rest it on the surface (block items stick out), popped out a bit if looked at.
			poseStack.translate(0.0F, 0.0F, ItemCountText.frontDepth(item, size) + (hovered ? HOVERED_OUT : 0.0F));
			poseStack.scale(size, size, size);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
	}

	private static Vector3f unit(final Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}
}
