package com.matheus.nouimod.client.render;

import com.matheus.nouimod.block.SmithingStationBlock;
import com.matheus.nouimod.block.entity.SmithingStationBlockEntity;
import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a smithing station's 3 items lying flat in a line across the top, a highlight on the
 * one being looked at, and what they'd make floating above as a hologram (armor as the worn
 * 3D model, so you can see a trim before you commit to it).
 */
public class SmithingStationRenderer implements BlockEntityRenderer<SmithingStationBlockEntity, SmithingStationRenderer.State> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	private static final float ITEM_SCALE = SmithingStationBlock.SLOT_PIXELS * PX;
	/** White, about 30% opaque. */
	private static final int HIGHLIGHT_COLOR = 0x50FFFFFF;

	public static class State extends BlockEntityRenderState {
		public Direction facing = Direction.NORTH;
		public final ItemStackRenderState[] items = {new ItemStackRenderState(), new ItemStackRenderState(), new ItemStackRenderState()};
		public final int[] counts = new int[3];
		/** The slot the player is looking at, or -1. */
		public int hoveredSlot = -1;
		/** Game time in ticks, including the fraction of the current tick, for the bob and spin. */
		public float time;
		public final ResultHologram.State hologram = new ResultHologram.State();
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;
	private final ResultHologram hologram;

	public SmithingStationRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
		this.hologram = new ResultHologram(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final SmithingStationBlockEntity station, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(station, state, partialTicks, cameraPosition, breakProgress);
		if (!NoUiConfig.on(Machine.SMITHING_STATION)) {
			return;
		}
		Level level = station.getLevel();
		BlockPos pos = station.getBlockPos();
		state.facing = station.getBlockState().getValue(SmithingStationBlock.FACING);
		state.time = level != null ? level.getGameTime() + partialTicks : 0;
		// The block is solid, so the light inside it is zero; use the light just above, where the items are.
		if (level != null) {
			state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.above());
		}
		int seed = (int) pos.asLong();
		for (int slot = 0; slot < 3; slot++) {
			ItemStack stack = station.getItem(slot);
			this.itemModelResolver.updateForTopItem(state.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = stack.getCount();
		}
		HitResult hit = Minecraft.getInstance().hitResult;
		state.hoveredSlot = hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
				&& blockHit.getBlockPos().equals(pos) && blockHit.getDirection() == Direction.UP
			? SmithingStationBlock.slotAt(station.getBlockState(), pos, blockHit)
			: -1;
		this.hologram.extract(station.getPreview(), state.hologram, level, seed);
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (!NoUiConfig.on(Machine.SMITHING_STATION)) {
			return;
		}
		Direction right = SmithingStationBlock.rightOf(state.facing);
		for (int slot = 0; slot < 3; slot++) {
			ItemStackRenderState item = state.items[slot];
			float across = SmithingStationBlock.SLOT_ACROSS_PIXELS[slot] * PX;
			if (slot == state.hoveredSlot) {
				submitHighlight(poseStack, collector, right, across);
			}
			if (item.isEmpty()) {
				continue;
			}
			poseStack.pushPose();
			poseStack.translate(0.5F + across * right.getStepX(), 1.0F + PX / 4.0F, 0.5F + across * right.getStepZ());
			poseStack.rotateDegrees(Axis.YP, 180.0F - state.facing.getOpposite().toYRot()); // top of the sprite points away from the player
			poseStack.rotateDegrees(Axis.XP, -90.0F);                                       // lay it flat, face up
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
		this.hologram.submit(state.hologram, poseStack, collector, state.time, new Vec3(0.5, SmithingStationBlockEntity.HOLOGRAM_Y, 0.5));
	}

	/** A see-through white square over the slot the player is looking at. */
	private static void submitHighlight(final PoseStack poseStack, final SubmitNodeCollector collector, final Direction right, final float across) {
		float half = (SmithingStationBlock.SLOT_PIXELS / 2.0F + 0.25F) * PX;
		float cx = 0.5F + across * right.getStepX();
		float cz = 0.5F + across * right.getStepZ();
		float y = 1.0F + PX / 8.0F; // just above the surface so it doesn't flicker into it
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			buffer.addVertex(pose, cx - half, y, cz - half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx - half, y, cz + half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx + half, y, cz + half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx + half, y, cz - half).setColor(HIGHLIGHT_COLOR);
		});
	}
}
