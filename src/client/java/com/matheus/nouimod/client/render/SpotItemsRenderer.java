package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import com.matheus.nouimod.client.HoveredItem;
import com.matheus.nouimod.chest.DispenserLayout;
import com.matheus.nouimod.chest.HopperLayout;
import com.matheus.nouimod.chest.SpotInteractions;
import com.matheus.nouimod.chest.Spots;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a hopper's, dispenser's or dropper's items flat on whichever face points toward you
 * (see {@link HopperLayout} and {@link DispenserLayout}). The one you're looking at pops out,
 * grows, and shows its count. Vanilla draws these blocks as normal blocks; this only adds the items.
 */
public class SpotItemsRenderer<T extends RandomizableContainerBlockEntity> implements BlockEntityRenderer<T, SpotItemsRenderer.State> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The looked-at item grows by this much and pops out of the surface. */
	private static final float HOVERED_GROWTH = 1.5F * PX;
	private static final float HOVERED_OUT = 1.0F * PX;

	public static class State extends BlockEntityRenderState {
		/** Room for the most slots any of these has (a dispenser's 9). */
		public final ItemStackRenderState[] items = new ItemStackRenderState[DispenserLayout.SLOTS];
		public final int[] counts = new int[DispenserLayout.SLOTS];
		public Spots.Spot @Nullable [] spots;
		public int hoveredSlot = -1;

		public State() {
			for (int slot = 0; slot < this.items.length; slot++) {
				this.items[slot] = new ItemStackRenderState();
			}
		}
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;
	private final SpotInteractions.Layout layout;

	public SpotItemsRenderer(final BlockEntityRendererProvider.Context context, final SpotInteractions.Layout layout) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
		this.layout = layout;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final T container, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(container, state, partialTicks, cameraPosition, breakProgress);
		Level level = container.getLevel();
		LocalPlayer player = Minecraft.getInstance().player;
		state.spots = null;
		state.hoveredSlot = -1;
		Machine machine = container instanceof HopperBlockEntity ? Machine.HOPPER : Machine.DISPENSER;
		if (level == null || player == null || container.isEmpty() || !NoUiConfig.on(machine)) {
			return;
		}
		BlockPos pos = container.getBlockPos();
		Vec3 eye = player.getEyePosition(partialTicks);
		state.spots = this.layout.spots(container.getBlockState(), pos, eye);
		// Light on the side the items are on (the block itself would be dark inside).
		state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.relative(state.spots[0].front()));

		int seed = (int) pos.asLong();
		for (int slot = 0; slot < state.spots.length; slot++) {
			ItemStack stack = container.getItem(slot);
			this.itemModelResolver.updateForTopItem(state.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = stack.getCount();
		}

		HitResult hit = Minecraft.getInstance().hitResult;
		if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)) {
			state.hoveredSlot = Spots.lookedAt(state.spots, eye, player.getViewVector(partialTicks), player.blockInteractionRange() + 1.0, container);
		}
		if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)) {
			HoveredItem.set(pos.immutable(), state.hoveredSlot); // -1 between items: still "in" it
		} else {
			HoveredItem.clear(pos);
		}
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.spots == null) {
			return;
		}
		Vec3 corner = Vec3.atLowerCornerOf(state.blockPos);
		for (int slot = 0; slot < state.spots.length; slot++) {
			ItemStackRenderState item = state.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			Spots.Spot spot = state.spots[slot];
			boolean hovered = slot == state.hoveredSlot;
			float size = spot.size() + (hovered ? HOVERED_GROWTH : 0.0F);
			Vec3 at = spot.centre().subtract(corner);
			poseStack.pushPose();
			poseStack.translate(at.x, at.y, at.z);
			// x = the item's right, y = its top, z = the way it faces.
			poseStack.mulPose(new Matrix4f().set(new Matrix3f(unit(spot.right()), unit(spot.up()), unit(spot.front()))));
			// Rest it on the surface (block items stick out), popped further out if looked at.
			poseStack.translate(0.0F, 0.0F, ItemCountText.frontDepth(item, size) + (hovered ? HOVERED_OUT : 0.0F));
			poseStack.pushPose();
			poseStack.scale(size, size, size);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (hovered && state.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[slot], size, state.lightCoords);
			}
			poseStack.popPose();
		}
	}

	private static Vector3f unit(final Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}
}
