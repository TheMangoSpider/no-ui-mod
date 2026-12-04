package com.matheus.nouimod.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * What clicking a hopper does, instead of opening its screen. Called from {@code HopperBlockMixin}.
 * A hopper has no lid: its items always show (see {@link HopperLayout}).
 * <ul>
 *   <li>Empty hand, looking at an item: take that stack.</li>
 *   <li>Holding something: put the stack in.</li>
 * </ul>
 */
public final class HopperInteractions {
	private HopperInteractions() {
	}

	public static InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player) {
		if (!(level.getBlockEntity(pos) instanceof HopperBlockEntity hopper)) {
			return InteractionResult.PASS;
		}
		int slot = HopperLayout.lookedAt(state, pos, player.getEyePosition(), player.getViewVector(1.0F), player.blockInteractionRange() + 1.0, hopper);
		if (slot < 0) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			hopper.unpackLootTable(player);
			ItemStack taken = hopper.removeItemNoUpdate(slot);
			hopper.setChanged();
			player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
			serverLevel.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
			serverLevel.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		}
		return InteractionResult.SUCCESS;
	}

	/**
	 * Puts as much of the held stack in as fits: topping up stacks of the same item first, then
	 * filling empty slots in order. (Like vanilla, where clicking a hopper with anything opens it,
	 * you sneak to place a block against a hopper.)
	 */
	public static InteractionResult useItemOn(final ItemStack fromHand, final Level level, final BlockPos pos, final Player player) {
		if (fromHand.isEmpty() || !(level.getBlockEntity(pos) instanceof HopperBlockEntity hopper)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}
		hopper.unpackLootTable(player);
		int room = 0;
		for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
			ItemStack inSlot = hopper.getItem(slot);
			if (inSlot.isEmpty()) {
				room += fromHand.getMaxStackSize();
			} else if (ItemStack.isSameItemSameComponents(inSlot, fromHand)) {
				room += inSlot.getMaxStackSize() - inSlot.getCount();
			}
		}
		if (room <= 0) {
			serverLevel.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return InteractionResult.SUCCESS;
		}
		ItemStack moving = fromHand.consumeAndReturn(Math.min(room, fromHand.getCount()), player);
		for (boolean topUpPass : new boolean[] {true, false}) {
			for (int slot = 0; slot < hopper.getContainerSize() && !moving.isEmpty(); slot++) {
				ItemStack inSlot = hopper.getItem(slot);
				if (topUpPass && !inSlot.isEmpty() && ItemStack.isSameItemSameComponents(inSlot, moving)) {
					int added = Math.min(moving.getCount(), inSlot.getMaxStackSize() - inSlot.getCount());
					inSlot.grow(added);
					moving.shrink(added);
				} else if (!topUpPass && inSlot.isEmpty()) {
					hopper.setItem(slot, moving.split(moving.getMaxStackSize()));
				}
			}
		}
		hopper.setChanged();
		serverLevel.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0F, 1.0F);
		serverLevel.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		return InteractionResult.SUCCESS;
	}
}
