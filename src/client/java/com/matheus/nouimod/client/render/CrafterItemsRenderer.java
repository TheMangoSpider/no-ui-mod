package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.crafter.CrafterLayout;
import com.matheus.nouimod.crafter.NoUiCrafter;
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
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a crafter's grid like the crafting station's: the 9 items lying flat in the cells of
 * its grid face, locked cells darkened, a highlight on the cell being looked at, and what it
 * would make floating out from the grid as a glowing, bobbing, spinning hologram.
 * Vanilla draws the crafter itself as a normal block; this only adds the rest.
 */
public class CrafterItemsRenderer implements BlockEntityRenderer<CrafterBlockEntity, CrafterItemsRenderer.State> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** Items are 2.9 pixels wide, nearly filling their 3.33-pixel cell (same as the crafting station). */
	private static final float ITEM_SCALE = 0.18F;
	private static final float HOLOGRAM_SCALE = 1.5F;
	/** How far out from the grid face the hologram floats. */
	private static final float HOLOGRAM_OUT = 0.55F;
	/** Locked cells: black, about 60% opaque. */
	private static final int LOCKED_COLOR = 0x99000000;
	/** The looked-at cell: white, about 30% opaque. */
	private static final int HIGHLIGHT_COLOR = 0x50FFFFFF;

	public static class State extends BlockEntityRenderState {
		public CrafterLayout.@Nullable Frame frame;
		public final ItemStackRenderState[] items = new ItemStackRenderState[9];
		public final int[] counts = new int[9];
		public final boolean[] locked = new boolean[9];
		public int hoveredCell = -1;
		public final ItemStackRenderState preview = new ItemStackRenderState();
		/** Game time in ticks, including the fraction of the current tick, for the bob and spin. */
		public float time;

		public State() {
			for (int cell = 0; cell < 9; cell++) {
				this.items[cell] = new ItemStackRenderState();
			}
		}
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public CrafterItemsRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final CrafterBlockEntity crafter, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(crafter, state, partialTicks, cameraPosition, breakProgress);
		Level level = crafter.getLevel();
		BlockPos pos = crafter.getBlockPos();
		if (!NoUiConfig.on(Machine.CRAFTER)) {
			state.frame = null; // vanilla's crafter, nothing drawn
			return;
		}
		CrafterLayout.Frame frame = CrafterLayout.frame(crafter.getBlockState());
		state.frame = frame;
		state.time = level != null ? level.getGameTime() + partialTicks : 0;
		// The crafter is solid, so the light inside it is zero; use the light in front of the grid.
		if (level != null) {
			state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.relative(frame.normal()));
		}

		int seed = (int) pos.asLong();
		for (int cell = 0; cell < 9; cell++) {
			ItemStack stack = crafter.getItem(cell);
			this.itemModelResolver.updateForTopItem(state.items[cell], stack, ItemDisplayContext.FIXED, level, null, seed + cell);
			state.counts[cell] = stack.getCount();
			state.locked[cell] = crafter.isSlotDisabled(cell);
		}
		ItemStack preview = crafter instanceof NoUiCrafter withPreview ? withPreview.nouimod$getPreview() : ItemStack.EMPTY;
		this.itemModelResolver.updateForTopItem(state.preview, preview, ItemDisplayContext.GROUND, level, null, seed);

		HitResult hit = Minecraft.getInstance().hitResult;
		state.hoveredCell = hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)
			? CrafterLayout.cellAt(crafter.getBlockState(), pos, blockHit)
			: -1;
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		CrafterLayout.Frame frame = state.frame;
		if (frame == null) {
			return;
		}
		poseStack.pushPose();
		// From here on: x = across the grid (to column 3), y = up the grid (to row 1),
		// z = out of the grid face, origin at the block's middle.
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(unit(frame.right()), unit(frame.up()), unit(frame.normal()))));

		for (int cell = 0; cell < 9; cell++) {
			float[] offset = CrafterLayout.cellOffset(cell);
			if (state.locked[cell]) {
				submitSquare(poseStack, collector, offset, CrafterLayout.CELL / 2.0F - 0.2F * PX, PX / 128.0F, LOCKED_COLOR);
			}
			ItemStackRenderState item = state.items[cell];
			if (item.isEmpty()) {
				continue;
			}
			poseStack.pushPose();
			// Rest the item on the face (block items stick out).
			poseStack.translate(offset[0], offset[1], 0.5F + ItemCountText.frontDepth(item, ITEM_SCALE) + PX / 64.0F);
			poseStack.pushPose();
			poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (state.counts[cell] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[cell], ITEM_SCALE, state.lightCoords);
			}
			poseStack.popPose();
		}
		if (state.hoveredCell >= 0) {
			submitSquare(poseStack, collector, CrafterLayout.cellOffset(state.hoveredCell), CrafterLayout.CELL / 2.0F, PX / 96.0F, HIGHLIGHT_COLOR);
		}
		poseStack.popPose();

		if (!state.preview.isEmpty()) {
			this.submitHologram(state, frame, poseStack, collector);
		}
	}

	/** A flat square on the grid face (in the grid frame), for locked cells and the highlight. */
	private static void submitSquare(
		final PoseStack poseStack, final SubmitNodeCollector collector, final float[] centre, final float half, final float lift, final int color
	) {
		float x0 = centre[0] - half;
		float x1 = centre[0] + half;
		float y0 = centre[1] - half;
		float y1 = centre[1] + half;
		float z = 0.5F + lift; // just off the surface so it doesn't flicker into it
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			buffer.addVertex(pose, x0, y0, z).setColor(color);
			buffer.addVertex(pose, x1, y0, z).setColor(color);
			buffer.addVertex(pose, x1, y1, z).setColor(color);
			buffer.addVertex(pose, x0, y1, z).setColor(color);
		});
	}

	/** The result, floating out from the grid face with the same bob and spin a dropped item has. */
	private void submitHologram(final State state, final CrafterLayout.Frame frame, final PoseStack poseStack, final SubmitNodeCollector collector) {
		float bob = (float) Math.sin(state.time / 10.0F) * 0.08F;
		Vec3 at = new Vec3(0.5, 0.5, 0.5).add(Vec3.atLowerCornerOf(frame.normal().getUnitVec3i()).scale(0.5 + HOLOGRAM_OUT + bob));
		poseStack.pushPose();
		poseStack.translate(at.x, at.y, at.z);
		poseStack.rotate(Axis.YP, state.time / 20.0F);
		poseStack.scale(HOLOGRAM_SCALE, HOLOGRAM_SCALE, HOLOGRAM_SCALE);
		// Centre the model on the spot, whatever its shape.
		AABB box = state.preview.getModelBoundingBox();
		poseStack.translate(0.0F, (float) -(box.minY + box.maxY) / 2.0F, 0.0F);
		// Full brightness so it glows evenly, even in the dark.
		state.preview.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	private static Vector3f unit(final Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}
}
