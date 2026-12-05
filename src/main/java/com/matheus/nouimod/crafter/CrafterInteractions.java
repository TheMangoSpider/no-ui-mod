package com.matheus.nouimod.crafter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * What clicking a crafter does, instead of opening its screen. Called from {@code CrafterBlockMixin}.
 * Crafting itself is unchanged: a redstone pulse crafts once and the result comes out the
 * front, into a container there if there is one, exactly like vanilla.
 * <ul>
 *   <li>Grid face, holding an item: put one into the cell you clicked.</li>
 *   <li>Grid face, empty hand: take that cell's items back, or if it's empty, lock or unlock it
 *       (locked cells take nothing, also not from hoppers, like vanilla's disabled slots).</li>
 *   <li>Front (the mouth), holding an item, with an empty grid: fill the grid with that item's
 *       recipe from your inventory, and lock the cells the recipe doesn't use. The held item is
 *       just the order; it isn't used.</li>
 * </ul>
 */
public final class CrafterInteractions {
	private CrafterInteractions() {
	}

	public static InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit) {
		int cell = CrafterLayout.cellAt(state, pos, hit);
		if (cell < 0 || !(level.getBlockEntity(pos) instanceof CrafterBlockEntity crafter)) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			ItemStack inCell = crafter.getItem(cell);
			if (!inCell.isEmpty()) {
				crafter.setItem(cell, ItemStack.EMPTY);
				player.getInventory().placeItemBackInInventory(inCell, Prediction.SERVER_ONLY);
				serverLevel.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
			} else {
				boolean wasLocked = crafter.isSlotDisabled(cell);
				crafter.setSlotState(cell, wasLocked); // "enabled" = it was locked
				serverLevel.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4F, wasLocked ? 1.0F : 0.75F);
			}
			crafter.setChanged();
			serverLevel.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
		}
		return InteractionResult.SUCCESS;
	}

	public static InteractionResult useItemOn(
		final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player, final InteractionHand hand,
		final BlockHitResult hit
	) {
		if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof CrafterBlockEntity crafter)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		int cell = CrafterLayout.cellAt(state, pos, hit);
		if (cell >= 0) {
			if (level instanceof ServerLevel serverLevel) {
				placeOne(serverLevel, crafter, cell, stack, player);
			}
			return InteractionResult.SUCCESS;
		}
		if (hit.getDirection() == CrafterLayout.frame(state).front()) {
			if (level instanceof ServerLevel serverLevel) {
				fillFromOutput(serverLevel, crafter, stack, player, hand);
			}
			return InteractionResult.SUCCESS;
		}
		// Any other face: act like a normal block (e.g. place a block against it).
		return InteractionResult.PASS;
	}

	/** Moves one item from the hand into a cell, if the cell isn't locked and has room for it. */
	private static void placeOne(final ServerLevel level, final CrafterBlockEntity crafter, final int cell, final ItemStack fromHand, final Player player) {
		ItemStack inCell = crafter.getItem(cell);
		boolean fits = inCell.isEmpty() || ItemStack.isSameItemSameComponents(inCell, fromHand) && inCell.getCount() < inCell.getMaxStackSize();
		if (crafter.isSlotDisabled(cell) || !fits) {
			level.playSound(null, crafter.getBlockPos(), SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return;
		}
		ItemStack one = fromHand.consumeAndReturn(1, player);
		crafter.setItem(cell, inCell.isEmpty() ? one : inCell.copyWithCount(inCell.getCount() + 1));
		crafter.setChanged();
		level.playSound(null, crafter.getBlockPos(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, crafter.getBlockPos());
	}

	// ---- Filling the grid from the result -----------------------------------------------------

	/**
	 * Finds a crafting recipe that makes the held item and that the player has every ingredient
	 * for, and moves one of each ingredient from their inventory into the right cells. If several
	 * recipes make it, the first one they can afford is used. Tells them (in red, above the
	 * hotbar) why, if it can't.
	 */
	private static void fillFromOutput(final ServerLevel level, final CrafterBlockEntity crafter, final ItemStack order, final Player player, final InteractionHand hand) {
		if (!crafter.isEmpty()) {
			fail(level, crafter, player, "message.nouimod.crafter_not_empty");
			return;
		}
		Inventory inventory = player.getInventory();
		// Never use the order itself as an ingredient.
		int orderSlot = hand == InteractionHand.MAIN_HAND ? inventory.getSelectedSlot() : -1;
		boolean anyRecipe = false;
		for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
			if (!(holder.value() instanceof CraftingRecipe recipe)) {
				continue;
			}
			List<Optional<Ingredient>> grid = ingredientGrid(recipe);
			if (grid == null || !makes(recipe, grid, order)) {
				continue;
			}
			anyRecipe = true;
			int[] from = findIngredients(grid, inventory, orderSlot);
			if (from != null) {
				fill(level, crafter, grid, from, inventory, player);
				return;
			}
		}
		fail(level, crafter, player, anyRecipe ? "message.nouimod.crafter_missing_materials" : "message.nouimod.crafter_no_recipe");
	}

	/**
	 * A recipe's ingredients laid out on the 3 by 3 grid: a shaped recipe in its shape (from the
	 * top left), a shapeless one in order. Null for special recipes (map cloning, fireworks and
	 * so on), which don't have a fixed list of ingredients.
	 */
	private static @Nullable List<Optional<Ingredient>> ingredientGrid(final CraftingRecipe recipe) {
		List<Optional<Ingredient>> grid = new ArrayList<>();
		for (int cell = 0; cell < 9; cell++) {
			grid.add(Optional.empty());
		}
		if (recipe instanceof ShapedRecipe shaped) {
			List<Optional<Ingredient>> pattern = shaped.getIngredients();
			for (int row = 0; row < shaped.getHeight(); row++) {
				for (int column = 0; column < shaped.getWidth(); column++) {
					grid.set(row * 3 + column, pattern.get(row * shaped.getWidth() + column));
				}
			}
			return grid;
		}
		if (recipe instanceof ShapelessRecipe shapeless) {
			List<Ingredient> ingredients = shapeless.placementInfo().ingredients();
			if (ingredients.size() > 9) {
				return null;
			}
			for (int i = 0; i < ingredients.size(); i++) {
				grid.set(i, Optional.of(ingredients.get(i)));
			}
			return grid;
		}
		return null;
	}

	/** Whether the recipe makes the ordered item, tried with the first item each ingredient accepts. */
	private static boolean makes(final CraftingRecipe recipe, final List<Optional<Ingredient>> grid, final ItemStack order) {
		List<ItemStack> example = new ArrayList<>();
		for (Optional<Ingredient> ingredient : grid) {
			example.add(ingredient.flatMap(i -> i.items().findFirst()).map(ItemStack::new).orElse(ItemStack.EMPTY));
		}
		return recipe.assemble(CraftingInput.of(3, 3, example)).is(order.getItem());
	}

	/**
	 * For each cell, which inventory slot to take its ingredient from (-1 for cells the recipe
	 * doesn't use), or null if the player is missing something.
	 */
	private static int @Nullable [] findIngredients(final List<Optional<Ingredient>> grid, final Inventory inventory, final int skipSlot) {
		NonNullList<ItemStack> items = inventory.getNonEquipmentItems();
		int[] left = new int[items.size()];
		for (int slot = 0; slot < items.size(); slot++) {
			left[slot] = slot == skipSlot ? 0 : items.get(slot).getCount();
		}
		int[] from = new int[9];
		for (int cell = 0; cell < 9; cell++) {
			from[cell] = -1;
			Optional<Ingredient> ingredient = grid.get(cell);
			if (ingredient.isEmpty()) {
				continue;
			}
			for (int slot = 0; slot < items.size() && from[cell] < 0; slot++) {
				if (left[slot] > 0 && ingredient.get().test(items.get(slot))) {
					left[slot]--;
					from[cell] = slot;
				}
			}
			if (from[cell] < 0) {
				return null;
			}
		}
		return from;
	}

	/** Moves the ingredients in and locks the cells the recipe doesn't use, so hoppers keep the shape. */
	private static void fill(
		final ServerLevel level, final CrafterBlockEntity crafter, final List<Optional<Ingredient>> grid, final int[] from, final Inventory inventory,
		final Player player
	) {
		for (int cell = 0; cell < 9; cell++) {
			boolean used = grid.get(cell).isPresent();
			crafter.setSlotState(cell, used);
			if (used) {
				crafter.setItem(cell, inventory.removeItem(from[cell], 1));
			}
		}
		inventory.setChanged();
		crafter.setChanged();
		level.playSound(null, crafter.getBlockPos(), SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, crafter.getBlockPos());
	}

	/** Red text above the hotbar, plus a "nope" sound. */
	private static void fail(final ServerLevel level, final CrafterBlockEntity crafter, final Player player, final String messageKey) {
		player.sendOverlayMessage(Component.translatable(messageKey).withStyle(ChatFormatting.RED));
		level.playSound(null, crafter.getBlockPos(), SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
