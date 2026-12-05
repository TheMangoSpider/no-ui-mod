package com.matheus.nouimod.grindstone;

import com.matheus.nouimod.util.AddedBlockEntities;
import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Added to vanilla grindstones (see {@code GrindstoneBlockMixin}): the 2 items on it. Grinding
 * is done by a throwaway vanilla grindstone menu, so what it takes, gives back and pays out in
 * XP is exactly vanilla's.
 *
 * <p>The items are kept in a container of our own rather than the block entity being one, so
 * hoppers leave grindstones alone, like vanilla.
 */
public class GrindstoneBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();

	private final SimpleContainer items = new SimpleContainer(GrindstoneLayout.SLOTS);

	public GrindstoneBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.GRINDSTONE_ENTITY, pos, state);
	}

	public Container items() {
		return this.items;
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/** Puts one item from the hand on the first free slot, if vanilla's grindstone takes it (tools, armor, enchanted things). */
	public void insert(final ServerLevel level, final ItemStack fromHand, final Player player) {
		GrindstoneMenu menu = this.vanillaMenu(level, player);
		for (int slot = 0; slot < GrindstoneLayout.SLOTS; slot++) {
			if (this.items.getItem(slot).isEmpty() && menu.getSlot(slot).mayPlace(fromHand)) {
				this.items.setItem(slot, fromHand.consumeAndReturn(1, player));
				level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
				level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
				this.changed(level);
				return;
			}
		}
		level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	/** Gives a slot's item back to the player. */
	public void take(final ServerLevel level, final int slot, final Player player) {
		ItemStack taken = this.items.removeItemNoUpdate(slot);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.changed(level);
	}

	/**
	 * Whether grinding would make anything: the two items combined (two of the same), or, if
	 * they don't combine, either one disenchanted on its own.
	 */
	public boolean canGrind(final ServerLevel level, final Player player) {
		if (hasResult(this.vanillaMenu(level, player, this.items.getItem(0), this.items.getItem(1)))) {
			return true;
		}
		for (int slot = 0; slot < GrindstoneLayout.SLOTS; slot++) {
			if (hasResult(this.vanillaMenu(level, player, this.items.getItem(slot), ItemStack.EMPTY))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Grinds once, exactly like taking the result from the screen: vanilla uses up the items,
	 * drops the XP and plays the sound. The results pop out of the grindstone.
	 *
	 * <p>Two of the same item are combined, like vanilla. Two items that vanilla wouldn't take
	 * together (say two different enchanted tools) are each disenchanted on their own instead.
	 */
	public void grind(final ServerLevel level, final Player player) {
		GrindstoneMenu both = this.vanillaMenu(level, player, this.items.getItem(0), this.items.getItem(1));
		if (hasResult(both)) {
			this.takeResult(level, player, both);
			this.items.setItem(0, both.getSlot(GrindstoneMenu.INPUT_SLOT).getItem().copy());
			this.items.setItem(1, both.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).getItem().copy());
		} else {
			boolean ground = false;
			for (int slot = 0; slot < GrindstoneLayout.SLOTS; slot++) {
				GrindstoneMenu alone = this.vanillaMenu(level, player, this.items.getItem(slot), ItemStack.EMPTY);
				if (hasResult(alone)) {
					this.takeResult(level, player, alone);
					this.items.setItem(slot, alone.getSlot(GrindstoneMenu.INPUT_SLOT).getItem().copy());
					ground = true;
				}
			}
			if (!ground) {
				return;
			}
		}
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.changed(level);
	}

	private static boolean hasResult(final GrindstoneMenu menu) {
		return !menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem().isEmpty();
	}

	/** Takes a menu's result the vanilla way (XP, sound, inputs used up) and pops it out of the grindstone. */
	private void takeResult(final ServerLevel level, final Player player, final GrindstoneMenu menu) {
		ItemStack result = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem().copy();
		menu.getSlot(GrindstoneMenu.RESULT_SLOT).onTake(player, result);
		ItemEntity drop = new ItemEntity(
			level, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.8, this.worldPosition.getZ() + 0.5, result, 0.0, 0.15, 0.0
		);
		drop.setDefaultPickUpDelay();
		level.addFreshEntity(drop);
	}

	/** A throwaway vanilla grindstone menu holding our items, to check where they can go. */
	private GrindstoneMenu vanillaMenu(final ServerLevel level, final Player player) {
		return this.vanillaMenu(level, player, this.items.getItem(0), this.items.getItem(1));
	}

	/**
	 * A throwaway vanilla grindstone menu holding the given items, which works out the result.
	 * It's never shown, and never closed (closing would hand its items to the player).
	 */
	private GrindstoneMenu vanillaMenu(final ServerLevel level, final Player player, final ItemStack input, final ItemStack additional) {
		GrindstoneMenu menu = new GrindstoneMenu(0, player.getInventory(), ContainerLevelAccess.create(level, this.worldPosition));
		menu.getSlot(GrindstoneMenu.INPUT_SLOT).set(input.copy());
		menu.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).set(additional.copy());
		return menu;
	}

	/** Saves and sends the items to nearby players. */
	private void changed(final ServerLevel level) {
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.items.setItem(0, input.read("First", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
		this.items.setItem(1, input.read("Second", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
		AddedBlockEntities.redrawOnClient(this);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		this.write(output);
	}

	private void write(final ValueOutput output) {
		output.store("First", ItemStack.OPTIONAL_CODEC, this.items.getItem(0));
		output.store("Second", ItemStack.OPTIONAL_CODEC, this.items.getItem(1));
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			this.write(output);
			return output.buildResult();
		}
	}

	/** If the grindstone is broken, its items pop off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropContents(this.level, pos, this.items);
		}
	}
}
