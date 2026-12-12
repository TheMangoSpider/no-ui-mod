package com.matheus.nouimod.chest;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking a hopper, dispenser or dropper does, instead of opening its screen. Called from
 * their mixins. These have no lid: their items always show, on whichever face points toward
 * the viewer (see {@link Spots}).
 * <ul>
 *   <li>Empty hand, looking at an item: take that stack. Sneaking: take every stack of that
 *       item (as much as fits in your inventory).</li>
 *   <li>Holding something: put the stack in.</li>
 * </ul>
 */
public final class SpotInteractions {
	private SpotInteractions() {
	}

	/** Where a block's items are shown for a viewer at the given eye position. */
	@FunctionalInterface
	public interface Layout {
		Spots.Spot[] spots(BlockState state, BlockPos pos, Vec3 eye);
	}

	public static InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final Layout layout) {
		if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container)) {
			return InteractionResult.PASS;
		}
		Vec3 eye = player.getEyePosition();
		int slot = Spots.lookedAt(layout.spots(state, pos, eye), eye, player.getViewVector(1.0F), player.blockInteractionRange() + 1.0, container);
		if (slot < 0) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel && player.isSecondaryUseActive() && NoUiConfig.on(Machine.SNEAK_TAKE_ALL)) {
			container.unpackLootTable(player);
			ChestInteractions.takeAllLike(serverLevel, pos, java.util.List.of(container), container.getItem(slot), player);
		} else if (level instanceof ServerLevel serverLevel) {
			container.unpackLootTable(player);
			ItemStack taken = container.removeItemNoUpdate(slot);
			container.setChanged();
			ChestInteractions.addToMainInventory(player, taken);
			player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
			serverLevel.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
			serverLevel.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		}
		return InteractionResult.SUCCESS;
	}

	/**
	 * Puts as much of the held stack in as fits: topping up stacks of the same item first, then
	 * filling empty slots in order. (Like vanilla, where clicking these with anything opens them,
	 * you sneak to place a block against one.)
	 */
	public static InteractionResult useItemOn(final ItemStack fromHand, final Level level, final BlockPos pos, final Player player) {
		if (fromHand.isEmpty() || !(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}
		container.unpackLootTable(player);
		int room = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack inSlot = container.getItem(slot);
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
			for (int slot = 0; slot < container.getContainerSize() && !moving.isEmpty(); slot++) {
				ItemStack inSlot = container.getItem(slot);
				if (topUpPass && !inSlot.isEmpty() && ItemStack.isSameItemSameComponents(inSlot, moving)) {
					int added = Math.min(moving.getCount(), inSlot.getMaxStackSize() - inSlot.getCount());
					inSlot.grow(added);
					moving.shrink(added);
				} else if (!topUpPass && inSlot.isEmpty()) {
					container.setItem(slot, moving.split(moving.getMaxStackSize()));
				}
			}
		}
		container.setChanged();
		serverLevel.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0F, 1.0F);
		serverLevel.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		return InteractionResult.SUCCESS;
	}
}
