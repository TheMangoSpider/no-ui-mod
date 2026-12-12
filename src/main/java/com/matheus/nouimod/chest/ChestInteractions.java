package com.matheus.nouimod.chest;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/**
 * What clicking a chest, ender chest, shulker box or barrel does, instead of opening its screen. Called
 * from the mixins. "Lid" below means a barrel's open end too.
 * <ul>
 *   <li>Closed lid: any right-click opens it.</li>
 *   <li>Open lid, empty hand, looking at an item: take that stack. Sneaking: take every stack
 *       of that item (as much as fits in your inventory).</li>
 *   <li>Open lid, empty hand, looking into the chest but between items: nothing (so a near miss
 *       doesn't shut the lid on you).</li>
 *   <li>Open lid, empty hand, clicking the outside of the chest, or sneaking: close it.</li>
 *   <li>Open lid, holding something: put the stack in, filling from the back row.</li>
 * </ul>
 * A normal chest or barrel keeps its items in its block entity (or both, for a double chest);
 * an ender chest uses the clicking player's own ender chest inventory.
 */
public final class ChestInteractions {
	private ChestInteractions() {
	}

	// ---- Normal chests (and trapped and copper ones) ---------------------------------------------

	public static InteractionResult useChestWithoutItem(
		final ChestBlock block, final BlockState state, final Level level, final BlockPos pos, final Player player, final Stat<Identifier> openStat
	) {
		return useWithoutItem(state, level, pos, player, isLidOpen(level, pos), chestContents(level), isChestBlocked(level, pos, state), (serverLevel, open) -> {
			BlockPos[] halves = ChestLayout.halves(pos, state);
			for (BlockPos half : halves) {
				if (level.getBlockEntity(half) instanceof ChestBlockEntity chest && chest instanceof NoUiChest lid) {
					if (open) {
						chest.unpackLootTable(player); // loot chests fill the first time they're opened
					}
					lid.nouimod$setLidOpen(open);
				}
				if (block instanceof TrappedChestBlock) {
					// Trapped chests give a redstone signal while open; tell the neighbours it changed.
					serverLevel.updateNeighborsAt(half, block);
					serverLevel.updateNeighborsAt(half.below(), block);
				}
			}
			playLidSound(serverLevel, halves, open ? block.getOpenChestSound() : block.getCloseChestSound());
			if (open) {
				player.awardStat(openStat);
				PiglinAi.angerNearbyPiglins(serverLevel, player, true);
			}
		});
	}

	public static InteractionResult useChestItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player) {
		return useItemOn(stack, state, level, pos, player, isLidOpen(level, pos), chestContents(level));
	}

	private static ChestLayout.Contents chestContents(final Level level) {
		return half -> level.getBlockEntity(half) instanceof ChestBlockEntity chest ? chest : null;
	}

	private static boolean isChestBlocked(final Level level, final BlockPos pos, final BlockState state) {
		for (BlockPos half : ChestLayout.halves(pos, state)) {
			if (ChestBlock.isChestBlockedAt(level, half)) {
				return true;
			}
		}
		return false;
	}

	// ---- Ender chests -----------------------------------------------------------------------------

	public static InteractionResult useEnderWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player) {
		// Like vanilla: a solid block on top keeps it shut.
		boolean blocked = level.getBlockState(pos.above()).isRedstoneConductor(level, pos.above());
		return useWithoutItem(state, level, pos, player, isLidOpen(level, pos), enderContents(player), blocked, (serverLevel, open) -> {
			if (level.getBlockEntity(pos) instanceof NoUiChest lid) {
				lid.nouimod$setLidOpen(open);
			}
			playLidSound(serverLevel, new BlockPos[] {pos}, open ? SoundEvents.ENDER_CHEST_OPEN : SoundEvents.ENDER_CHEST_CLOSE);
			if (open) {
				player.awardStat(Stats.OPEN_ENDERCHEST);
				PiglinAi.angerNearbyPiglins(serverLevel, player, true);
			}
		});
	}

	public static InteractionResult useEnderItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player) {
		return useItemOn(stack, state, level, pos, player, isLidOpen(level, pos), enderContents(player));
	}

	/** Every ender chest shows the player's own items. */
	private static ChestLayout.Contents enderContents(final Player player) {
		return half -> player.getEnderChestInventory();
	}

	// ---- Shulker boxes ------------------------------------------------------------------------------

	/**
	 * @param canOpen  vanilla's check that nothing is in the way of the lid
	 */
	public static InteractionResult useShulkerWithoutItem(
		final ShulkerBoxBlock block, final BlockState state, final Level level, final BlockPos pos, final Player player, final boolean canOpen
	) {
		return useWithoutItem(state, level, pos, player, isLidOpen(level, pos), shulkerContents(level), !canOpen, (serverLevel, open) -> {
			if (level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity shulker && shulker instanceof NoUiShulker lid) {
				if (open) {
					shulker.unpackLootTable(player);
					// No front of its own: the items face whoever opened it, from then until it closes.
					lid.nouimod$setFront(ChestLayout.frontToward(state.getValue(ShulkerBoxBlock.FACING), player.getEyePosition().subtract(Vec3.atCenterOf(pos))));
				}
				lid.nouimod$setLidOpen(open);
			}
			playLidSound(serverLevel, new BlockPos[] {pos}, open ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE);
			if (open) {
				player.awardStat(Stats.OPEN_SHULKER_BOX);
				PiglinAi.angerNearbyPiglins(serverLevel, player, true);
			}
		});
	}

	public static InteractionResult useShulkerItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player) {
		return useItemOn(stack, state, level, pos, player, isLidOpen(level, pos), shulkerContents(level));
	}

	private static ChestLayout.Contents shulkerContents(final Level level) {
		return half -> level.getBlockEntity(half) instanceof ShulkerBoxBlockEntity shulker ? shulker : null;
	}

	// ---- Barrels -----------------------------------------------------------------------------------

	/** A barrel's own "open" property (which shows the open-end texture) is its lid. */
	public static InteractionResult useBarrelWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player) {
		return useWithoutItem(state, level, pos, player, state.getValue(BarrelBlock.OPEN), barrelContents(level), false, (serverLevel, open) -> {
			if (open && level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
				barrel.unpackLootTable(player); // loot barrels fill the first time they're opened
			}
			serverLevel.setBlock(pos, state.setValue(BarrelBlock.OPEN, open), Block.UPDATE_ALL);
			// Vanilla plays it from just in front of the open end.
			Vec3 at = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(state.getValue(BarrelBlock.FACING).getUnitVec3i()).scale(0.5));
			serverLevel.playSound(
				null, at.x, at.y, at.z, open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS,
				0.5F, serverLevel.getRandom().nextFloat() * 0.1F + 0.9F
			);
			if (open) {
				player.awardStat(Stats.OPEN_BARREL);
				PiglinAi.angerNearbyPiglins(serverLevel, player, true);
			}
		});
	}

	public static InteractionResult useBarrelItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player) {
		return useItemOn(stack, state, level, pos, player, state.getValue(BarrelBlock.OPEN), barrelContents(level));
	}

	private static ChestLayout.Contents barrelContents(final Level level) {
		return half -> level.getBlockEntity(half) instanceof BarrelBlockEntity barrel ? barrel : null;
	}

	// ---- Shared -----------------------------------------------------------------------------------

	private static boolean isLidOpen(final Level level, final BlockPos pos) {
		return level.getBlockEntity(pos) instanceof NoUiChest lid && lid.nouimod$isLidOpen();
	}

	/** Opens or closes the lid (server only): the chest-specific part, after which we add the shared effects. */
	@FunctionalInterface
	private interface LidChange {
		void apply(ServerLevel level, boolean open);
	}

	private static InteractionResult useWithoutItem(
		final BlockState state, final Level level, final BlockPos pos, final Player player, final boolean open, final ChestLayout.Contents contents,
		final boolean blocked, final LidChange lidChange
	) {
		if (contents.at(pos) == null) {
			return InteractionResult.PASS;
		}
		if (open) {
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getViewVector(1.0F);
			double reach = player.blockInteractionRange() + 1.0;
			ChestLayout.Hit hit = ChestLayout.lookedAt(level, pos, state, eye, look, reach, contents);
			if (hit != null) {
				if (level instanceof ServerLevel serverLevel) {
					if (player.isSecondaryUseActive() && NoUiConfig.on(Machine.SNEAK_TAKE_ALL)) {
						takeAllLike(serverLevel, hit.pos(), allContainers(pos, state, contents), contents.at(hit.pos()).getItem(hit.slot()), player);
					} else {
						take(serverLevel, hit, contents.at(hit.pos()), player);
					}
				}
				return InteractionResult.SUCCESS;
			}
			if (!player.isSecondaryUseActive() && ChestLayout.looksInside(level, pos, state, eye, look, reach)) {
				return InteractionResult.SUCCESS; // a near miss: don't close the lid on them
			}
		}
		if (!open && blocked) {
			return InteractionResult.SUCCESS; // vanilla won't open it either
		}
		if (level instanceof ServerLevel serverLevel) {
			lidChange.apply(serverLevel, !open);
			serverLevel.gameEvent(player, !open ? GameEvent.CONTAINER_OPEN : GameEvent.CONTAINER_CLOSE, pos);
		}
		return InteractionResult.SUCCESS;
	}

	private static InteractionResult useItemOn(
		final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player, final boolean open,
		final ChestLayout.Contents contents
	) {
		if (stack.isEmpty() || !open) {
			// Closed: open it, same as with an empty hand (vanilla also opens a chest whatever you hold).
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel serverLevel) {
			List<Container> halves = new ArrayList<>();
			for (BlockPos half : ChestLayout.halves(pos, state)) {
				Container items = contents.at(half);
				if (items != null && !halves.contains(items)) {
					halves.add(items);
				}
			}
			insert(serverLevel, pos, halves, stack, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** This chest's containers: one, or both halves of a double chest (an ender chest's just once). */
	private static List<Container> allContainers(final BlockPos pos, final BlockState state, final ChestLayout.Contents contents) {
		List<Container> containers = new ArrayList<>();
		for (BlockPos half : ChestLayout.halves(pos, state)) {
			Container items = contents.at(half);
			if (items != null && !containers.contains(items)) {
				containers.add(items);
			}
		}
		return containers;
	}

	/** Adds a stack to the main inventory from its top-left slot, leaving any remainder in the stack. */
	static void addToMainInventory(final Player player, final ItemStack stack) {
		var inventory = player.getInventory();
		for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
			for (int row = 0; row < 3 && !stack.isEmpty(); row++) {
				for (int column = 0; column < 9 && !stack.isEmpty(); column++) {
					int slot = 9 + row * 9 + column;
					ItemStack inSlot = inventory.getItem(slot);
					if (pass == 0) {
						if (inSlot.isEmpty() || !ItemStack.isSameItemSameComponents(inSlot, stack)) {
							continue;
						}
						int room = Math.min(inSlot.getMaxStackSize(), inventory.getMaxStackSize()) - inSlot.getCount();
						int added = Math.min(stack.getCount(), room);
						inSlot.grow(added);
						stack.shrink(added);
					} else if (inSlot.isEmpty()) {
						int amount = Math.min(stack.getCount(), Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize()));
						inventory.setItem(slot, stack.split(amount));
					}
				}
			}
		}
	}

	/** Takes every stack of the same item as {@code like} (see {@link #takeAll}), with the sound. */
	public static void takeAllLike(final ServerLevel level, final BlockPos pos, final List<Container> containers, final ItemStack like, final Player player) {
		if (takeAll(containers, like, player)) {
			level.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 0.8F);
			level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		} else {
			level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
	}

	/**
	 * Moves every stack of the same item as {@code like} (same components too, like vanilla's
	 * double-click) into the player's inventory, as much as fits; the rest stays put. Returns
	 * whether anything moved. Also used for hoppers, dispensers and chest boats and minecarts.
	 */
	public static boolean takeAll(final List<Container> containers, final ItemStack like, final Player player) {
		if (like.isEmpty()) {
			return false;
		}
		ItemStack target = like.copy();
		boolean moved = false;
		for (Container items : containers) {
			for (int slot = 0; slot < items.getContainerSize(); slot++) {
				ItemStack inSlot = items.getItem(slot);
				if (inSlot.isEmpty() || !ItemStack.isSameItemSameComponents(inSlot, target)) {
					continue;
				}
				ItemStack moving = inSlot.copy();
				addToMainInventory(player, moving);
				player.getInventory().add(moving); // leaves in "moving" whatever didn't fit
				moved |= moving.getCount() != inSlot.getCount();
				items.setItem(slot, moving.isEmpty() ? ItemStack.EMPTY : moving);
				if (!moving.isEmpty()) {
					items.setChanged();
					return moved; // inventory full
				}
			}
			items.setChanged();
		}
		return moved;
	}

	private static void playLidSound(final ServerLevel level, final BlockPos[] halves, final SoundEvent sound) {
		Vec3 middle = Vec3.ZERO;
		for (BlockPos half : halves) {
			middle = middle.add(Vec3.atCenterOf(half).scale(1.0 / halves.length));
		}
		level.playSound(null, middle.x, middle.y, middle.z, sound, SoundSource.BLOCKS, 0.5F, level.getRandom().nextFloat() * 0.1F + 0.9F);
	}

	/** Gives one slot's whole stack to the player. */
	private static void take(final ServerLevel level, final ChestLayout.Hit hit, final Container items, final Player player) {
		if (items == null) {
			return;
		}
		ItemStack taken = items.removeItemNoUpdate(hit.slot());
		items.setChanged();
		addToMainInventory(player, taken);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, hit.pos(), SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, hit.pos());
	}

	/**
	 * Puts as much of the held stack in as fits: first topping up stacks of the same item, then
	 * filling empty slots, back row first and left to right across both halves of a double chest.
	 */
	private static void insert(final ServerLevel level, final BlockPos pos, final List<Container> halves, final ItemStack fromHand, final Player player) {
		// Like vanilla: shulker boxes (and anything else that can't go in a container item) don't go in shulker boxes.
		boolean intoShulker = halves.stream().anyMatch(items -> items instanceof ShulkerBoxBlockEntity);
		if (intoShulker && !fromHand.getItem().canFitInsideContainerItems()) {
			level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		if (!insertStack(halves, fromHand, player)) {
			level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
	}

	/**
	 * Moves as much of the held stack in as fits (see {@link #insert}), without any sound.
	 * Returns false if there was no room at all. Also used for chest boats and chest minecarts.
	 */
	public static boolean insertStack(final List<Container> halves, final ItemStack fromHand, final Player player) {
		// Slots in fill order: row by row, and within a row across every half from left to right.
		List<int[]> order = new ArrayList<>(); // {half index, slot}
		for (int row = 0; row < ChestLayout.ROWS; row++) {
			for (int h = 0; h < halves.size(); h++) {
				for (int column = 0; column < ChestLayout.COLUMNS; column++) {
					order.add(new int[] {h, row * ChestLayout.COLUMNS + column});
				}
			}
		}

		int room = 0;
		for (int[] spot : order) {
			ItemStack inSlot = halves.get(spot[0]).getItem(spot[1]);
			if (inSlot.isEmpty()) {
				room += fromHand.getMaxStackSize();
			} else if (ItemStack.isSameItemSameComponents(inSlot, fromHand)) {
				room += inSlot.getMaxStackSize() - inSlot.getCount();
			}
		}
		if (room <= 0) {
			return false;
		}
		ItemStack moving = fromHand.consumeAndReturn(Math.min(room, fromHand.getCount()), player);

		for (boolean topUpPass : new boolean[] {true, false}) {
			for (int[] spot : order) {
				if (moving.isEmpty()) {
					break;
				}
				Container items = halves.get(spot[0]);
				ItemStack inSlot = items.getItem(spot[1]);
				if (topUpPass && !inSlot.isEmpty() && ItemStack.isSameItemSameComponents(inSlot, moving)) {
					int added = Math.min(moving.getCount(), inSlot.getMaxStackSize() - inSlot.getCount());
					inSlot.grow(added);
					moving.shrink(added);
				} else if (!topUpPass && inSlot.isEmpty()) {
					items.setItem(spot[1], moving.split(moving.getMaxStackSize()));
				}
			}
		}
		for (Container items : halves) {
			items.setChanged();
		}
		return true;
	}
}
