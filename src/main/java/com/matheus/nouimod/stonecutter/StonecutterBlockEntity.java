package com.matheus.nouimod.stonecutter;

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
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Added to vanilla stonecutters (see {@code StonecutterBlockMixin}): the stack sitting on the
 * blade. Cutting is done by a throwaway vanilla stonecutter menu, so what can be cut, into
 * what and how many, and the sound, are exactly vanilla's.
 */
public class StonecutterBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();

	private ItemStack input = ItemStack.EMPTY;

	public StonecutterBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.STONECUTTER_ENTITY, pos, state);
	}

	/** The stack on the blade. Don't change it. */
	public ItemStack input() {
		return this.input;
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/**
	 * Puts the held stack on the blade, if it can be cut into anything. The same item tops up
	 * the stack there; a different one swaps with it.
	 */
	public void insert(final ServerLevel level, final ItemStack fromHand, final Player player) {
		if (!level.recipeAccess().stonecutterRecipes().acceptsInput(fromHand)) {
			level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		if (ItemStack.isSameItemSameComponents(this.input, fromHand)) {
			int room = this.input.getMaxStackSize() - this.input.getCount();
			if (room <= 0) {
				level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
				return;
			}
			this.input.grow(fromHand.consumeAndReturn(room, player).getCount());
		} else {
			if (!this.input.isEmpty()) {
				player.getInventory().placeItemBackInInventory(this.input, Prediction.SERVER_ONLY);
			}
			this.input = fromHand.consumeAndReturn(fromHand.getCount(), player);
		}
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	/** Gives the stack on the blade back to the player. */
	public void take(final ServerLevel level, final Player player) {
		if (this.input.isEmpty()) {
			return;
		}
		player.getInventory().placeItemBackInInventory(this.input, Prediction.SERVER_ONLY);
		this.input = ItemStack.EMPTY;
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	/**
	 * Cuts the input into option {@code index} (in the order the vanilla screen lists them),
	 * once or, with {@code all}, until the stack runs out. Exactly like taking the result from
	 * the screen; what's made goes into the player's inventory.
	 */
	public void cut(final ServerLevel level, final Player player, final int index, final boolean all) {
		if (this.input.isEmpty()) {
			return;
		}
		// Never shown, and never closed (closing would hand its items to the player).
		StonecutterMenu menu = new StonecutterMenu(0, player.getInventory(), ContainerLevelAccess.create(level, this.worldPosition));
		menu.getSlot(StonecutterMenu.INPUT_SLOT).set(this.input.copy());
		if (!menu.clickMenuButton(player, index)) {
			return;
		}
		Slot result = menu.getSlot(StonecutterMenu.RESULT_SLOT);
		int times = all ? this.input.getCount() : 1;
		for (int i = 0; i < times && result.hasItem(); i++) {
			ItemStack made = result.getItem().copy();
			result.onTake(player, made); // uses up one input, plays the sound, sets up the next result
			player.getInventory().placeItemBackInInventory(made, Prediction.SERVER_ONLY);
		}
		this.input = menu.getSlot(StonecutterMenu.INPUT_SLOT).getItem().copy();
		this.changed(level, player);
	}

	/** Saves and sends the stack to nearby players. */
	private void changed(final ServerLevel level, final Player player) {
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.input = input.read("Input", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		AddedBlockEntities.redrawOnClient(this);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.store("Input", ItemStack.OPTIONAL_CODEC, this.input);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.store("Input", ItemStack.OPTIONAL_CODEC, this.input);
			return output.buildResult();
		}
	}

	/** If the stonecutter is broken, the stack on it pops off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.input);
		}
	}
}
