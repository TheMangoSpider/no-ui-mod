package com.matheus.nouimod.anvil;

import com.matheus.nouimod.util.AddedBlockEntities;
import com.matheus.nouimod.mixin.AnvilMenuAccess;
import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Added to vanilla anvils (normal, chipped and damaged; see {@code AnvilBlockMixin}): the 2
 * items lying on top, the name to give the result, and what vanilla's anvil logic says the
 * result and cost would be. That's worked out on the server with a throwaway vanilla anvil menu
 * (so every rule matches vanilla exactly) and sent to the client for the readout.
 */
public class AnvilBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Vanilla shows "Too Expensive!" from this many levels up (except in creative). */
	public static final int TOO_EXPENSIVE = 40;

	private ItemStack left = ItemStack.EMPTY;
	private ItemStack right = ItemStack.EMPTY;
	/** What the left item will be called, like the anvil screen's name box; starts as its current name. */
	private String itemName = "";
	private ItemStack result = ItemStack.EMPTY;
	private int cost;
	/** How many of the right item a repair uses up (0 if it's not a material repair). */
	private int materialCost;

	public AnvilBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.ANVIL_ENTITY, pos, state);
	}

	public ItemStack getItem(final int slot) {
		return slot == 0 ? this.left : this.right;
	}

	public String getItemName() {
		return this.itemName;
	}

	public ItemStack getResult() {
		return this.result;
	}

	public int getCost() {
		return this.cost;
	}

	public int getMaterialCost() {
		return this.materialCost;
	}

	private void setItem(final int slot, final ItemStack stack) {
		if (slot == 0) {
			// A different item on the left: the name box starts over with its name, like the screen.
			if (!ItemStack.isSameItemSameComponents(stack, this.left)) {
				this.itemName = stack.isEmpty() ? "" : stack.getHoverName().getString();
			}
			this.left = stack;
		} else {
			this.right = stack;
		}
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/**
	 * Puts as much of the held stack as fits on a slot: the one clicked, or for a click around
	 * them, the left if it's empty and otherwise the right. (Whole stacks, since the anvil can
	 * rename a whole stack at once and repairs can use several materials.)
	 */
	public void insert(final ServerLevel level, final int clickedSlot, final ItemStack fromHand, final Player player) {
		int slot = clickedSlot >= 0 ? clickedSlot : this.left.isEmpty() ? 0 : 1;
		ItemStack inSlot = this.getItem(slot);
		int room = inSlot.isEmpty() ? fromHand.getMaxStackSize()
			: ItemStack.isSameItemSameComponents(inSlot, fromHand) ? inSlot.getMaxStackSize() - inSlot.getCount() : 0;
		if (room <= 0) {
			level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		ItemStack moved = fromHand.consumeAndReturn(Math.min(room, fromHand.getCount()), player);
		this.setItem(slot, inSlot.isEmpty() ? moved : inSlot.copyWithCount(inSlot.getCount() + moved.getCount()));
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.recompute(level, player);
	}

	/** Gives a slot's whole stack back to the player. */
	public void take(final ServerLevel level, final int slot, final Player player) {
		ItemStack taken = this.getItem(slot);
		this.setItem(slot, ItemStack.EMPTY);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.recompute(level, player);
	}

	/** Sets the name the result will get (from the readout's name line). */
	public void rename(final ServerLevel level, final String name, final Player player) {
		if (this.left.isEmpty()) {
			return;
		}
		this.itemName = name.length() > AnvilMenu.MAX_NAME_LENGTH ? name.substring(0, AnvilMenu.MAX_NAME_LENGTH) : name;
		this.recompute(level, player);
	}

	/**
	 * Uses the anvil once, exactly like taking the result from the screen: vanilla takes the
	 * levels, uses up the inputs (only as many materials as the repair needs) and maybe wears the
	 * anvil down a stage. The result pops out on top.
	 */
	public void work(final ServerLevel level, final Player player) {
		AnvilMenu menu = this.vanillaMenu(level, player);
		ItemStack made = menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().copy();
		if (made.isEmpty() || !((AnvilMenuAccess) menu).nouimod$mayPickup(player, true)) {
			if (menu.getCost() > 0) {
				Component why = menu.getCost() >= TOO_EXPENSIVE && !player.hasInfiniteMaterials()
					? Component.translatable("container.repair.expensive")
					: Component.translatable("message.nouimod.anvil_not_enough_levels", menu.getCost());
				player.sendOverlayMessage(why.copy().withStyle(ChatFormatting.RED));
			}
			level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}

		// Empty ourselves first: if the anvil wears down, vanilla swaps the block, and we don't
		// want our items dropping out as the old block goes.
		this.left = ItemStack.EMPTY;
		this.right = ItemStack.EMPTY;
		((AnvilMenuAccess) menu).nouimod$onTake(player, made);
		ItemStack leftOver = menu.getSlot(AnvilMenu.INPUT_SLOT).getItem().copy();
		ItemStack rightOver = menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).getItem().copy();

		ItemEntity drop = new ItemEntity(
			level, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.1, this.worldPosition.getZ() + 0.5, made, 0.0, 0.15, 0.0
		);
		drop.setDefaultPickUpDelay();
		level.addFreshEntity(drop);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));

		// Whatever's left (spare materials) goes back on the anvil, which may be a new, more
		// worn one now, or pops off if the anvil broke.
		if (level.getBlockEntity(this.worldPosition) instanceof AnvilBlockEntity now) {
			now.left = leftOver;
			now.right = rightOver;
			now.itemName = leftOver.isEmpty() ? "" : leftOver.getHoverName().getString();
			now.recompute(level, player);
		} else {
			Containers.dropItemStack(level, this.worldPosition.getX(), this.worldPosition.getY(), this.worldPosition.getZ(), leftOver);
			Containers.dropItemStack(level, this.worldPosition.getX(), this.worldPosition.getY(), this.worldPosition.getZ(), rightOver);
		}
	}

	/**
	 * A throwaway vanilla anvil menu holding our items and name, which works out the result and
	 * cost. It's never shown, and never closed (closing would hand its items to the player).
	 */
	private AnvilMenu vanillaMenu(final ServerLevel level, final Player player) {
		AnvilMenu menu = new AnvilMenu(0, player.getInventory(), ContainerLevelAccess.create(level, this.worldPosition));
		menu.getSlot(AnvilMenu.INPUT_SLOT).set(this.left.copy());
		menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(this.right.copy());
		menu.setItemName(this.itemName);
		return menu;
	}

	/** Works out the result and cost again (as {@code player} would see it), saves, and sends it all out. */
	private void recompute(final ServerLevel level, final Player player) {
		AnvilMenu menu = this.vanillaMenu(level, player);
		this.result = menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().copy();
		this.cost = menu.getCost();
		this.materialCost = ((AnvilMenuAccess) menu).nouimod$getRepairItemCountCost();
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.left = input.read("Left", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.right = input.read("Right", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.itemName = input.getStringOr("Name", "");
		this.result = input.read("Result", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.cost = input.getIntOr("Cost", 0);
		this.materialCost = input.getIntOr("MaterialCost", 0);
		AddedBlockEntities.redrawOnClient(this);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		this.write(output);
	}

	private void write(final ValueOutput output) {
		output.store("Left", ItemStack.OPTIONAL_CODEC, this.left);
		output.store("Right", ItemStack.OPTIONAL_CODEC, this.right);
		output.putString("Name", this.itemName);
		output.store("Result", ItemStack.OPTIONAL_CODEC, this.result);
		output.putInt("Cost", this.cost);
		output.putInt("MaterialCost", this.materialCost);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: everything, for drawing the items and the readout. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			this.write(output);
			return output.buildResult();
		}
	}

	// ---- Breaking or falling ------------------------------------------------------------------

	/** If the anvil is broken or starts falling, its items pop off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.left);
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.right);
		}
	}
}
