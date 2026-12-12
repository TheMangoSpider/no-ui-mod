package com.matheus.nouimod.client.render;

import com.matheus.nouimod.block.FurnaceStationBlock;
import com.matheus.nouimod.block.entity.FurnaceStationBlockEntity;
import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Vec3i;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a furnace, blast furnace or smoker station's 3 slots flat on its front, over the
 * openings in its texture (each kind's layout is in {@link FurnaceStationBlock.Kind}).
 * No hologram: with a furnace you usually know what you'll get.
 */
public class FurnaceStationRenderer implements BlockEntityRenderer<FurnaceStationBlockEntity, FurnaceStationRenderState> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** Items are 4 texture pixels wide: as tall as the openings in the texture. */
	private static final float ITEM_SCALE = 4.0F * PX;
	/** Half the width of the highlight square, in texture pixels: as big as an item, so side-by-side spots don't overlap. */
	private static final float HIGHLIGHT_HALF_PIXELS = 2.0F;
	/** White, about 30% opaque. */
	private static final int HIGHLIGHT_COLOR = 0x50FFFFFF;

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public FurnaceStationRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public FurnaceStationRenderState createRenderState() {
		return new FurnaceStationRenderState();
	}

	@Override
	public void extractRenderState(
		final FurnaceStationBlockEntity furnace,
		final FurnaceStationRenderState state,
		final float partialTicks,
		final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(furnace, state, partialTicks, cameraPosition, breakProgress);
		if (!NoUiConfig.on(Machine.SMELTERS)) {
			return;
		}
		Level level = furnace.getLevel();
		BlockPos pos = furnace.getBlockPos();
		FrontAndTop orientation = furnace.getBlockState().getValue(FurnaceStationBlock.ORIENTATION);
		state.kind = FurnaceStationBlock.kindOf(furnace.getBlockState());
		state.front = orientation.front();
		state.top = orientation.top();
		state.right = FurnaceStationBlock.rightOf(orientation);
		// The block is solid, so the light inside it is zero; use the light in front of it.
		if (level != null) {
			state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.relative(state.front));
		}

		int seed = (int) pos.asLong();
		for (int slot = 0; slot < 3; slot++) {
			this.itemModelResolver.updateForTopItem(state.items[slot], furnace.getItem(slot), ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = furnace.getItem(slot).getCount();
		}

		HitResult hit = Minecraft.getInstance().hitResult;
		state.hoveredSlot = hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)
			? FurnaceStationBlock.slotAt(furnace.getBlockState(), pos, blockHit)
			: -1;
	}

	@Override
	public void submit(
		final FurnaceStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera
	) {
		if (!NoUiConfig.on(Machine.SMELTERS)) {
			return;
		}
		poseStack.pushPose();
		// Turn so that, from here on, x = the viewer's right, y = up on the texture and
		// z = out of the front, with the origin at the middle of the block.
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(
			unit(state.right.getUnitVec3i()), unit(state.top.getUnitVec3i()), unit(state.front.getUnitVec3i())
		)));

		for (int slot = 0; slot < 3; slot++) {
			ItemStackRenderState item = state.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			poseStack.pushPose();
			// Rest the item's back on the front face.
			poseStack.translate(across(state.kind, slot), up(state.kind, slot), 0.5F + ItemCountText.frontDepth(item, ITEM_SCALE) + PX / 64.0F);
			poseStack.pushPose();
			poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (state.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[slot], ITEM_SCALE, state.lightCoords);
			}
			poseStack.popPose();
		}

		if (state.hoveredSlot >= 0) {
			submitHighlight(state.kind, state.hoveredSlot, poseStack, collector);
		}
		poseStack.popPose();
	}

	/** A slot's centre, in blocks from the middle of the front: toward the viewer's right. */
	private static float across(final FurnaceStationBlock.Kind kind, final int slot) {
		return (kind.slotX(slot) - 8.0F) * PX;
	}

	/** A slot's centre, in blocks from the middle of the front: up the texture. */
	private static float up(final FurnaceStationBlock.Kind kind, final int slot) {
		return (8.0F - kind.slotY(slot)) * PX;
	}

	/** A see-through white square over the slot the player is looking at. */
	private static void submitHighlight(
		final FurnaceStationBlock.Kind kind, final int slot, final PoseStack poseStack, final SubmitNodeCollector collector
	) {
		float half = HIGHLIGHT_HALF_PIXELS * PX;
		float x0 = across(kind, slot) - half;
		float x1 = across(kind, slot) + half;
		float y0 = up(kind, slot) - half;
		float y1 = up(kind, slot) + half;
		float z = 0.5F + PX / 128.0F; // just off the surface so it doesn't flicker into it
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			buffer.addVertex(pose, x0, y0, z).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x1, y0, z).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x1, y1, z).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x0, y1, z).setColor(HIGHLIGHT_COLOR);
		});
	}

	private static org.joml.Vector3f unit(final Vec3i v) {
		return new org.joml.Vector3f(v.getX(), v.getY(), v.getZ());
	}
}
