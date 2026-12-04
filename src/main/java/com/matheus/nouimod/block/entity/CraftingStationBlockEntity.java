package com.matheus.nouimod.block.entity;

import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Holds the 3x3 grid that sits on top of a crafting station, plus the result it would make.
 *
 * <p>The result ("preview") is worked out on the server, because the client doesn't have the
 * recipe list, and then sent to the client with the grid so the renderer can show the hologram.
 */
public class CraftingStationBlockEntity extends BlockEntity implements Clearable {
	private static final Logger LOGGER = LogUtils.getLogger();
	public static final int SIZE = 3;
	/** Height above the block's bottom where the hologram floats (and where crafted items appear). */
	public static final double HOLOGRAM_Y = 1.55;

	private final NonNullList<ItemStack> grid = NonNullList.withSize(SIZE * SIZE, ItemStack.EMPTY);
	private ItemStack preview = ItemStack.EMPTY;

	public CraftingStationBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.CRAFTING_STATION_ENTITY, pos, state);
	}

	// ---- Reading -------------------------------------------------------------------------

	public ItemStack getItem(final int slot) {
		return this.grid.get(slot);
	}

	public NonNullList<ItemStack> getGrid() {
		return this.grid;
	}

	public ItemStack getPreview() {
		return this.preview;
	}

	public boolean hasPreview() {
		return !this.preview.isEmpty();
	}

	/** A cell accepts an item if it's empty, or holds the same item and isn't full. */
	public boolean canPlace(final int slot, final ItemStack stack) {
		ItemStack inCell = this.grid.get(slot);
		return inCell.isEmpty()
			|| ItemStack.isSameItemSameComponents(inCell, stack) && inCell.getCount() < inCell.getMaxStackSize();
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/** Moves one item from the player's hand into a cell. */
	public void place(final ServerLevel level, final int slot, final ItemStack fromHand, final Player player) {
		ItemStack one = fromHand.consumeAndReturn(1, player);
		ItemStack inCell = this.grid.get(slot);
		if (inCell.isEmpty()) {
			this.grid.set(slot, one);
		} else {
			inCell.grow(1);
		}
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onGridChanged(level);
	}

	/** Gives a cell's whole stack back to the player (or drops it if their inventory is full). */
	public void take(final ServerLevel level, final int slot, final Player player) {
		ItemStack taken = this.grid.get(slot);
		this.grid.set(slot, ItemStack.EMPTY);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onGridChanged(level);
	}

	/**
	 * Crafts once: uses up one item from each filled cell, leaves containers behind (milk bucket →
	 * bucket), and pops the result out where the hologram was. Same rules as vanilla's result slot.
	 */
	public void craft(final ServerLevel level, final Player player) {
		CraftingInput.Positioned positioned = CraftingInput.ofPositioned(SIZE, SIZE, this.grid);
		CraftingInput input = positioned.input();
		// Look the recipe up again instead of trusting the stored preview, in case anything changed.
		Optional<RecipeHolder<CraftingRecipe>> match = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
		if (match.isEmpty()) {
			this.onGridChanged(level);
			return;
		}

		CraftingRecipe recipe = match.get().value();
		ItemStack result = recipe.assemble(input);
		if (result.isEmpty()) {
			return;
		}
		NonNullList<ItemStack> remaining = recipe.getRemainingItems(input);

		for (int y = 0; y < input.height(); y++) {
			for (int x = 0; x < input.width(); x++) {
				int slot = x + positioned.left() + (y + positioned.top()) * SIZE;
				ItemStack inCell = this.grid.get(slot);
				ItemStack leftover = remaining.get(x + y * input.width());
				if (!inCell.isEmpty()) {
					inCell.shrink(1);
					if (inCell.isEmpty()) {
						this.grid.set(slot, ItemStack.EMPTY);
					}
				}
				if (!leftover.isEmpty()) {
					ItemStack nowInCell = this.grid.get(slot);
					if (nowInCell.isEmpty()) {
						this.grid.set(slot, leftover);
					} else if (ItemStack.isSameItemSameComponents(nowInCell, leftover)) {
						nowInCell.grow(leftover.getCount());
					} else {
						player.getInventory().placeItemBackInInventory(leftover, Prediction.SERVER_ONLY);
					}
				}
			}
		}

		result.onCraftedBy(player, result.getCount()); // stats + advancements, like normal crafting
		player.awardRecipes(java.util.List.of(match.get()));

		ItemEntity drop = new ItemEntity(
			level, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + HOLOGRAM_Y - 0.25, this.worldPosition.getZ() + 0.5, result, 0.0, 0.1, 0.0
		);
		drop.setDefaultPickUpDelay();
		level.addFreshEntity(drop);
		level.playSound(null, this.worldPosition, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onGridChanged(level);
	}

	/** Re-runs the recipe lookup, saves, and sends the new grid and preview to nearby players. */
	private void onGridChanged(final ServerLevel level) {
		CraftingInput input = CraftingInput.of(SIZE, SIZE, this.grid);
		this.preview = level.recipeAccess()
			.getRecipeFor(RecipeType.CRAFTING, input, level)
			.map(recipe -> recipe.value().assemble(input))
			.orElse(ItemStack.EMPTY);
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.grid.clear();
		ContainerHelper.loadAllItems(input, this.grid);
		this.preview = input.read("Preview", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, this.grid, true);
		output.store("Preview", ItemStack.OPTIONAL_CODEC, this.preview);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: the grid and the preview. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.grid, true);
			output.store("Preview", ItemStack.OPTIONAL_CODEC, this.preview);
			return output.buildResult();
		}
	}

	// ---- Breaking the block -----------------------------------------------------------------

	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropContents(this.level, pos, this.grid);
		}
	}

	@Override
	public void clearContent() {
		this.grid.clear();
		this.preview = ItemStack.EMPTY;
	}
}
