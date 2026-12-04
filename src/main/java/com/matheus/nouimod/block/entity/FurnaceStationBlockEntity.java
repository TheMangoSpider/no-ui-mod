package com.matheus.nouimod.block.entity;

import com.matheus.nouimod.block.FurnaceStationBlock;
import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.slf4j.Logger;

/**
 * A normal furnace, blast furnace or smoker underneath (same cooking, fuel, XP, hoppers and
 * comparators, all from vanilla's furnace code), plus: items go in and out by clicking the front, and the 3 slots
 * are sent to the client so the renderer can draw them on the front.
 */
public class FurnaceStationBlockEntity extends AbstractFurnaceBlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();
	public static final int SLOT_INPUT = 0;
	public static final int SLOT_FUEL = 1;
	public static final int SLOT_RESULT = 2;

	/** What the client last got, so we only send updates when something actually changed. */
	private final NonNullList<ItemStack> lastSent = NonNullList.withSize(3, ItemStack.EMPTY);

	public FurnaceStationBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.FURNACE_STATION_ENTITY, pos, state, FurnaceStationBlock.kindOf(state).recipeType);
	}

	public static void tick(final Level level, final BlockPos pos, final BlockState state, final FurnaceStationBlockEntity furnace) {
		ServerLevel serverLevel = (ServerLevel) level;
		AbstractFurnaceBlockEntity.serverTick(serverLevel, pos, state, furnace);
		// Smelting, burning fuel and hoppers all change the slots without telling us; catch it here.
		furnace.sendIfChanged(serverLevel);
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/**
	 * Puts as much of the held stack as fits into a slot. If the item doesn't belong where the
	 * player clicked (coal in the smelt spot, ore in the fuel spot), it goes in the other slot instead.
	 * Clicking the result spot with an item sends it wherever it belongs.
	 */
	public void insert(final ServerLevel level, final int clickedSlot, final ItemStack fromHand, final Player player) {
		RecipeType<? extends AbstractCookingRecipe> recipeType = FurnaceStationBlock.kindOf(this.getBlockState()).recipeType;
		boolean smeltable = level.recipeAccess().getRecipeFor(recipeType, new SingleRecipeInput(fromHand), level).isPresent();
		boolean fuel = fromHand.has(DataComponents.COOKING_FUEL);
		int first = clickedSlot == SLOT_RESULT ? (smeltable ? SLOT_INPUT : SLOT_FUEL) : clickedSlot;
		int second = first == SLOT_INPUT ? SLOT_FUEL : SLOT_INPUT;

		for (int slot : new int[] {first, second}) {
			boolean belongs = slot == SLOT_INPUT ? smeltable : fuel;
			int room = this.roomFor(slot, fromHand);
			if (belongs && room > 0) {
				ItemStack inSlot = this.getItem(slot);
				ItemStack moved = fromHand.consumeAndReturn(Math.min(room, fromHand.getCount()), player);
				// setItem (not grow) so the furnace notices a new input and restarts the cook timer.
				this.setItem(slot, inSlot.isEmpty() ? moved : inSlot.copyWithCount(inSlot.getCount() + moved.getCount()));
				this.setChanged();
				level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
				level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
				this.sendIfChanged(level);
				return;
			}
		}
	}

	/** How many more of this item a slot can take: 0 if it holds something else or is full. */
	private int roomFor(final int slot, final ItemStack stack) {
		ItemStack inSlot = this.getItem(slot);
		if (inSlot.isEmpty()) {
			return stack.getMaxStackSize();
		}
		return ItemStack.isSameItemSameComponents(inSlot, stack) ? inSlot.getMaxStackSize() - inSlot.getCount() : 0;
	}

	/** Gives a slot's whole stack to the player. Taking the result also gives the XP, like vanilla. */
	public void take(final ServerLevel level, final int slot, final Player player) {
		ItemStack taken = this.getItem(slot);
		this.setItem(slot, ItemStack.EMPTY);
		this.setChanged();
		if (slot == SLOT_RESULT) {
			taken.onCraftedBy(player, taken.getCount()); // stats + advancements
			if (player instanceof ServerPlayer serverPlayer) {
				this.awardUsedRecipesAndPopExperience(serverPlayer);
			}
		}
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.sendIfChanged(level);
	}

	private void sendIfChanged(final ServerLevel level) {
		boolean changed = false;
		for (int slot = 0; slot < this.lastSent.size(); slot++) {
			ItemStack now = this.getItem(slot);
			if (!ItemStack.matches(now, this.lastSent.get(slot))) {
				this.lastSent.set(slot, now.copy());
				changed = true;
			}
		}
		if (changed) {
			level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
		}
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		// Empty slots aren't saved, so clear first or a slot that just emptied would keep its old item.
		this.items.clear();
		super.loadAdditional(input);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: just the 3 slots. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.items, true);
			return output.buildResult();
		}
	}

	// ---- Required by the vanilla base class (the screen is never opened) ----------------------

	@Override
	protected Component getDefaultName() {
		return Component.translatable(this.getBlockState().getBlock().getDescriptionId());
	}

	@Override
	protected AbstractContainerMenu createMenu(final int containerId, final Inventory inventory) {
		return switch (FurnaceStationBlock.kindOf(this.getBlockState())) {
			case FURNACE -> new FurnaceMenu(containerId, inventory, this, this.dataAccess);
			case BLAST_FURNACE -> new BlastFurnaceMenu(containerId, inventory, this, this.dataAccess);
			case SMOKER -> new SmokerMenu(containerId, inventory, this, this.dataAccess);
		};
	}
}
