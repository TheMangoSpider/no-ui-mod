package com.matheus.nouimod.block.entity;

import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Holds the 3 items lying on a smithing station, plus what they'd make.
 *
 * <p>The result ("preview") is worked out on the server, because the client doesn't have the
 * recipe list, and then sent to the client with the items so the renderer can show the hologram.
 */
public class SmithingStationBlockEntity extends BlockEntity implements Clearable {
	private static final Logger LOGGER = LogUtils.getLogger();
	public static final int TEMPLATE = 0;
	public static final int BASE = 1;
	public static final int ADDITION = 2;
	/** Height above the block's bottom where the hologram floats (and where smithed items appear). */
	public static final double HOLOGRAM_Y = 1.55;
	/** Which items each slot accepts: the same lists vanilla's smithing screen uses. */
	private static final List<ResourceKey<RecipePropertySet>> SLOT_ITEMS = List.of(
		RecipePropertySet.SMITHING_TEMPLATE, RecipePropertySet.SMITHING_BASE, RecipePropertySet.SMITHING_ADDITION
	);

	private final NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
	private ItemStack preview = ItemStack.EMPTY;

	public SmithingStationBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.SMITHING_STATION_ENTITY, pos, state);
	}

	public ItemStack getItem(final int slot) {
		return this.items.get(slot);
	}

	public ItemStack getPreview() {
		return this.preview;
	}

	public boolean hasPreview() {
		return !this.preview.isEmpty();
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/**
	 * Moves one item from the hand into a slot: the one clicked if it takes that item, otherwise
	 * the first one that does (so a template clicked onto the ingot slot still lands right).
	 * {@code clickedSlot} is -1 for a click around the slots.
	 */
	public void place(final ServerLevel level, final int clickedSlot, final ItemStack fromHand, final Player player) {
		int slot = -1;
		if (clickedSlot >= 0 && this.accepts(level, clickedSlot, fromHand)) {
			slot = clickedSlot;
		}
		for (int other = 0; other < 3 && slot < 0; other++) {
			if (this.accepts(level, other, fromHand)) {
				slot = other;
			}
		}
		if (slot < 0) {
			level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		ItemStack inSlot = this.items.get(slot);
		ItemStack one = fromHand.consumeAndReturn(1, player);
		this.items.set(slot, inSlot.isEmpty() ? one : inSlot.copyWithCount(inSlot.getCount() + 1));
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onItemsChanged(level);
	}

	/** Whether a slot takes this item: the right kind for it, and empty or holding the same with room. */
	private boolean accepts(final ServerLevel level, final int slot, final ItemStack stack) {
		if (!level.recipeAccess().propertySet(SLOT_ITEMS.get(slot)).test(stack)) {
			return false;
		}
		ItemStack inSlot = this.items.get(slot);
		return inSlot.isEmpty() || ItemStack.isSameItemSameComponents(inSlot, stack) && inSlot.getCount() < inSlot.getMaxStackSize();
	}

	/** Gives a slot's whole stack back to the player (or drops it if their inventory is full). */
	public void take(final ServerLevel level, final int slot, final Player player) {
		ItemStack taken = this.items.get(slot);
		this.items.set(slot, ItemStack.EMPTY);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onItemsChanged(level);
	}

	/**
	 * Smiths once: uses up one of each item, and pops the result out where the hologram was.
	 * Same rules as vanilla's smithing screen.
	 */
	public void smith(final ServerLevel level, final Player player) {
		SmithingRecipeInput input = this.input();
		// Look the recipe up again instead of trusting the stored preview, in case anything changed.
		Optional<RecipeHolder<SmithingRecipe>> match = level.recipeAccess().getRecipeFor(RecipeType.SMITHING, input, level);
		ItemStack result = match.map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
		if (result.isEmpty()) {
			this.onItemsChanged(level);
			return;
		}
		for (int slot = 0; slot < 3; slot++) {
			this.items.get(slot).shrink(1);
		}
		result.onCraftedBy(player, result.getCount()); // stats + advancements, like the screen
		player.awardRecipes(List.of(match.get()));

		ItemEntity drop = new ItemEntity(
			level, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + HOLOGRAM_Y - 0.25, this.worldPosition.getZ() + 0.5, result, 0.0, 0.1, 0.0
		);
		drop.setDefaultPickUpDelay();
		level.addFreshEntity(drop);
		level.levelEvent(1044, this.worldPosition, 0); // vanilla's smithing table sound
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.onItemsChanged(level);
	}

	private SmithingRecipeInput input() {
		return new SmithingRecipeInput(this.items.get(TEMPLATE), this.items.get(BASE), this.items.get(ADDITION));
	}

	/** Works out the result again, saves, and sends the items and result to nearby players. */
	private void onItemsChanged(final ServerLevel level) {
		SmithingRecipeInput input = this.input();
		this.preview = level.recipeAccess()
			.getRecipeFor(RecipeType.SMITHING, input, level)
			.map(recipe -> recipe.value().assemble(input))
			.orElse(ItemStack.EMPTY);
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.items.clear();
		ContainerHelper.loadAllItems(input, this.items);
		this.preview = input.read("Preview", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, this.items, true);
		output.store("Preview", ItemStack.OPTIONAL_CODEC, this.preview);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** What the client receives: the items and the result. */
	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.items, true);
			output.store("Preview", ItemStack.OPTIONAL_CODEC, this.preview);
			return output.buildResult();
		}
	}

	// ---- Breaking the block -----------------------------------------------------------------

	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropContents(this.level, pos, this.items);
		}
	}

	@Override
	public void clearContent() {
		this.items.clear();
		this.preview = ItemStack.EMPTY;
	}
}
