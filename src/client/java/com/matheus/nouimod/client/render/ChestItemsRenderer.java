package com.matheus.nouimod.client.render;

import com.matheus.nouimod.chest.ChestLayout;
import com.matheus.nouimod.client.ClientEnderChest;
import com.matheus.nouimod.chest.NoUiChest;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Vanilla's chest renderer, plus: while the lid is open, the chest's items stand inside it in
 * rows (see {@link ChestLayout}). The one you're looking at lifts up, grows, and shows its count.
 * Replaces vanilla's renderer for normal, trapped, copper and ender chests. An ender chest
 * shows your own ender chest items.
 */
public class ChestItemsRenderer<T extends BlockEntity & LidBlockEntity> extends ChestRenderer<T> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	/** The looked-at item: 5 pixels wide (big enough to read its count), lifted and pulled forward. */
	private static final float HOVERED_SCALE = 5.0F * PX;
	private static final float HOVERED_LIFT = 3.0F * PX;
	private static final float HOVERED_OUT = 1.0F * PX;

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public ChestItemsRenderer(final BlockEntityRendererProvider.Context context) {
		super(context);
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public ChestRenderState createRenderState() {
		return new ChestItemsRenderState();
	}

	@Override
	public void extractRenderState(
		final T chest, final ChestRenderState vanillaState, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		super.extractRenderState(chest, vanillaState, partialTicks, cameraPosition, breakProgress);
		ChestItemsRenderState state = (ChestItemsRenderState) vanillaState;
		BlockState blockState = chest.getBlockState();
		// Only while the lid is (at least partly) open: no point resolving 27 item models for a shut chest.
		Container items = contentsOf(chest);
		state.showItems = state.open > 0.0F && items != null;
		state.hoveredSlot = -1;
		if (!state.showItems) {
			return;
		}

		Level level = chest.getLevel();
		BlockPos pos = chest.getBlockPos();
		state.right = ChestLayout.right(blockState);
		int seed = (int) pos.asLong();
		for (int slot = 0; slot < state.items.length; slot++) {
			ItemStack stack = slot < items.getContainerSize() ? items.getItem(slot) : ItemStack.EMPTY;
			this.itemModelResolver.updateForTopItem(state.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = stack.getCount();
			state.offsets[slot] = ChestLayout.slotOffset(blockState, slot);
		}

		// Which item is the player looking at? Same test the server uses to decide what a click takes.
		LocalPlayer player = Minecraft.getInstance().player;
		HitResult hit = Minecraft.getInstance().hitResult;
		if (player != null && level != null && chest instanceof NoUiChest lid && lid.nouimod$isLidOpen()
			&& hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && isThisChest(blockHit.getBlockPos(), pos, blockState)) {
			ChestLayout.Hit looked = ChestLayout.lookedAt(
				level, pos, blockState, player.getEyePosition(partialTicks), player.getViewVector(partialTicks), player.blockInteractionRange() + 1.0,
				half -> contentsOf(level.getBlockEntity(half))
			);
			if (looked != null && looked.pos().equals(pos)) {
				state.hoveredSlot = looked.slot();
			}
		}
	}

	/** Where a chest's items are: in the chest itself, or for an ender chest, this player's own. */
	private static @Nullable Container contentsOf(final @Nullable BlockEntity blockEntity) {
		if (blockEntity instanceof ChestBlockEntity chest) {
			return chest;
		}
		return blockEntity instanceof EnderChestBlockEntity ? ClientEnderChest.ITEMS : null;
	}

	/** True for this block and, in a double chest, its other half. */
	private static boolean isThisChest(final BlockPos target, final BlockPos pos, final BlockState state) {
		for (BlockPos half : ChestLayout.halves(pos, state)) {
			if (half.equals(target)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void submit(final ChestRenderState vanillaState, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		super.submit(vanillaState, poseStack, collector, camera);
		ChestItemsRenderState state = (ChestItemsRenderState) vanillaState;
		if (!state.showItems) {
			return;
		}

		poseStack.pushPose();
		// From here on: x = the viewer's right, y = up, z = out of the front, origin at the block's middle.
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(unit(state.right), unit(Direction.UP), unit(state.facing))));

		for (int slot = 0; slot < state.items.length; slot++) {
			ItemStackRenderState item = state.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			float[] offset = state.offsets[slot];
			boolean hovered = slot == state.hoveredSlot;
			float scale = hovered ? HOVERED_SCALE : ChestLayout.ITEM_SCALE;
			poseStack.pushPose();
			poseStack.translate(offset[0], offset[1] + (hovered ? HOVERED_LIFT : 0.0F), offset[2] + (hovered ? HOVERED_OUT : 0.0F));
			poseStack.pushPose();
			poseStack.scale(scale, scale, scale);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (hovered && state.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[slot], scale, state.lightCoords);
			}
			poseStack.popPose();
		}
		poseStack.popPose();
	}

	private static Vector3f unit(final Direction direction) {
		return new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
	}
}
