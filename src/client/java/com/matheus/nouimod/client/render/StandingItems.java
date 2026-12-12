package com.matheus.nouimod.client.render;

import com.matheus.nouimod.chest.ChestLayout;
import com.matheus.nouimod.client.HoveredItem;
import com.matheus.nouimod.config.NoUiConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The items standing in an open chest, ender chest or barrel, laid out by {@link ChestLayout}.
 * Part of each renderer's per-frame snapshot: filled in {@link #extract}, drawn in {@link #submit}.
 * The one you're looking at lifts up, grows, and shows its count.
 */
public final class StandingItems {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The looked-at item: 5 pixels wide (big enough to read its count), lifted (if standing) and pulled forward. */
	private static final float HOVERED_SCALE = 5.0F * PX;
	private static final float HOVERED_LIFT = 3.0F * PX;
	private static final float HOVERED_OUT = 1.0F * PX;
	private static final int SLOTS = ChestLayout.COLUMNS * ChestLayout.ROWS;

	public boolean show;
	public ChestLayout.Frame frame = new ChestLayout.Frame(Direction.EAST, Direction.UP, Direction.SOUTH, 0.0F, 0.0F, 0.0F, false, 0.0F, 0.0F);
	private final ItemStackRenderState[] items = new ItemStackRenderState[SLOTS];
	private final int[] counts = new int[SLOTS];
	private final float[][] offsets = new float[SLOTS][];
	/** The slot the player is looking at, or -1. */
	private int hoveredSlot = -1;
	private float itemSizeMultiplier = 1.0F;
	private boolean offsetsReady;

	public StandingItems() {
		for (int slot = 0; slot < SLOTS; slot++) {
			this.items[slot] = new ItemStackRenderState();
		}
	}

	/**
	 * Copies what to draw out of the block.
	 *
	 * @param open      whether to show the items at all
	 * @param items     where this block's items are
	 * @param contents  where the items are for any block of the same kind (for a double chest's
	 *                  other half), for working out which one the player is looking at
	 */
	public void extract(
		final BlockEntity blockEntity, final boolean open, final Container items, final ChestLayout.Contents contents,
		final ItemModelResolver resolver, final float partialTicks
	) {
		this.show = open;
		this.hoveredSlot = -1;
		if (!open) {
			return; // no point resolving 27 item models for a closed one
		}
		Level level = blockEntity.getLevel();
		BlockPos pos = blockEntity.getBlockPos();
		BlockState blockState = blockEntity.getBlockState();
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 eye = player != null ? player.getEyePosition(partialTicks) : Vec3.atCenterOf(pos);
		this.reframe(ChestLayout.frame(level, pos, blockState));
		if (blockEntity instanceof BarrelBlockEntity) {
			this.itemSizeMultiplier = (float) (NoUiConfig.barrelItemSize() * PX) / this.frame.itemScale();
		} else if (blockEntity instanceof ShulkerBoxBlockEntity) {
			this.itemSizeMultiplier = (float) (NoUiConfig.shulkerItemSize() * PX) / this.frame.itemScale();
		} else if (blockEntity instanceof ChestBlockEntity || blockEntity instanceof EnderChestBlockEntity) {
			this.itemSizeMultiplier = (float) (NoUiConfig.chestItemSize() * PX) / this.frame.itemScale();
		} else {
			this.itemSizeMultiplier = 1.0F;
		}

		int seed = (int) pos.asLong();
		for (int slot = 0; slot < SLOTS; slot++) {
			ItemStack stack = slot < items.getContainerSize() ? items.getItem(slot) : ItemStack.EMPTY;
			resolver.updateForTopItem(this.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			this.counts[slot] = stack.getCount();
		}

		// Which item is the player looking at? Same test the server uses to decide what a click takes.
		HitResult hit = Minecraft.getInstance().hitResult;
		boolean inside = false;
		ChestLayout.Hit looked = null;
		if (player != null && level != null && hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
			&& isThisBlock(blockHit.getBlockPos(), pos, blockState)) {
			Vec3 look = player.getViewVector(partialTicks);
			double reach = player.blockInteractionRange() + 1.0;
			looked = ChestLayout.lookedAt(level, pos, blockState, eye, look, reach, contents);
			if (looked != null && looked.pos().equals(pos)) {
				this.hoveredSlot = looked.slot();
			}
			// Only while it's really open (contents given): aiming into it, on an item or a gap.
			inside = looked != null || (contents.at(pos) != null && ChestLayout.looksInside(level, pos, blockState, eye, look, reach));
		}
		if (looked != null) {
			// Both halves run this test. Publish the actual hit half so the other renderer
			// can't replace it with a gap result for its own half.
			HoveredItem.set(looked.pos().immutable(), looked.slot());
		} else if (inside) {
			HoveredItem.set(pos.immutable(), -1);
		} else {
			HoveredItem.clear(pos);
		}
	}

	/**
	 * Copies what to draw for a chest that isn't a block (on a chest boat or minecart), drawn in
	 * its own block space with {@code frame}. Which item is looked at is set later, with
	 * {@link #setHoveredSlot}, once the chest's exact place on screen is known.
	 */
	public void extractFor(final Level level, final Container items, final ChestLayout.Frame frame, final int seed, final ItemModelResolver resolver) {
		this.show = true;
		this.hoveredSlot = -1;
		this.reframe(frame);
		this.itemSizeMultiplier = (float) (NoUiConfig.chestItemSize() * PX) / this.frame.itemScale();
		for (int slot = 0; slot < SLOTS; slot++) {
			ItemStack stack = slot < items.getContainerSize() ? items.getItem(slot) : ItemStack.EMPTY;
			resolver.updateForTopItem(this.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			this.counts[slot] = stack.getCount();
		}
	}

	/** Lays the items out again in another frame (a minecart's chest only knows its frame when drawn). */
	public void reframe(final ChestLayout.Frame frame) {
		if (this.offsetsReady && this.frame.equals(frame)) {
			return;
		}
		this.frame = frame;
		for (int slot = 0; slot < SLOTS; slot++) {
			this.offsets[slot] = ChestLayout.slotOffset(frame, slot);
		}
		this.offsetsReady = true;
	}

	public void setHoveredSlot(final int slot) {
		this.hoveredSlot = slot;
	}

	/** True for this block and, in a double chest, its other half. */
	private static boolean isThisBlock(final BlockPos target, final BlockPos pos, final BlockState state) {
		for (BlockPos half : ChestLayout.halves(pos, state)) {
			if (half.equals(target)) {
				return true;
			}
		}
		return false;
	}

	/** Draws the items. The pose must be at the block's corner, as renderers get it. */
	public void submit(final PoseStack poseStack, final SubmitNodeCollector collector, final Font font, final int lightCoords) {
		if (!this.show) {
			return;
		}
		poseStack.pushPose();
		// From here on: x = across to the viewer's right, y = the way the items stand,
		// z = the way they face, origin at the block's middle.
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(unit(this.frame.right()), unit(this.frame.up()), unit(this.frame.front()))));

		for (int slot = 0; slot < SLOTS; slot++) {
			ItemStackRenderState item = this.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			float[] offset = this.offsets[slot];
			boolean hovered = slot == this.hoveredSlot;
			float scale = (hovered ? HOVERED_SCALE : this.frame.itemScale()) * this.itemSizeMultiplier;
			// Standing items lift up when looked at; flat ones (on a barrel) just pop out of the face.
			float lift = hovered && !this.frame.flat() ? HOVERED_LIFT : 0.0F;
			float out = hovered ? HOVERED_OUT : 0.0F;
			if (this.frame.flat()) {
				out += ItemCountText.frontDepth(item, scale); // rest block items on the face, not half inside it
			}
			poseStack.pushPose();
			poseStack.translate(offset[0], offset[1] + lift, offset[2] + out);
			poseStack.pushPose();
			poseStack.scale(scale, scale, scale);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (hovered && this.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, font, item, this.counts[slot], scale, lightCoords);
			}
			poseStack.popPose();
		}
		poseStack.popPose();
	}

	private static Vector3f unit(final Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}
}
