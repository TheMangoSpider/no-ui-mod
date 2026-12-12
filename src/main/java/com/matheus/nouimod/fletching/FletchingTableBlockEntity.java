package com.matheus.nouimod.fletching;

import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/** The arrows lying on a fletching table. See {@link FletchingTableBlock}. */
public class FletchingTableBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Arrows each potion tips. */
	public static final int ARROWS_PER_POTION = 2;

	private ItemStack arrows = ItemStack.EMPTY;
	/**
	 * Which way the arrows lie (radians around the table), fixed when they're first
	 * put down: pointing away from whoever put them.
	 */
	private float arrowsYaw;

	public FletchingTableBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.FLETCHING_TABLE_ENTITY, pos, state);
	}

	/** The arrows on the table. Don't change them. */
	public ItemStack arrows() {
		return this.arrows;
	}

	public float arrowsYaw() {
		return this.arrowsYaw;
	}

	// ---- Changing (server only)
	// --------------------------------------------------------------

	/**
	 * A click with something in hand: arrows go on, glowstone or a potion makes
	 * arrows from them.
	 */
	public void use(final ServerLevel level, final ItemStack held, final Player player) {
		boolean worked;
		if (held.is(Items.ARROW)) {
			worked = this.addArrows(level, held, player);
		} else if (held.is(Items.GLOWSTONE_DUST)) {
			worked = this.makeSpectral(level, held, player);
		} else if (isPotion(held)) {
			worked = this.makeTipped(level, held, player);
		} else {
			worked = false;
		}
		if (!worked) {
			level.playSound(null, this.worldPosition, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
	}

	private static boolean isPotion(final ItemStack stack) {
		return (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION))
				&& stack.has(DataComponents.POTION_CONTENTS);
	}

	private boolean addArrows(final ServerLevel level, final ItemStack held, final Player player) {
		int room = Math.min(held.getCount(), this.arrows.isEmpty() ? held.getMaxStackSize()
				: this.arrows.getMaxStackSize() - this.arrows.getCount());
		if (room <= 0) {
			return false;
		}
		ItemStack added = held.consumeAndReturn(room, player);
		if (this.arrows.isEmpty()) {
			this.arrows = added;
			this.arrowsYaw = (float) Math.atan2(player.getX() - (this.worldPosition.getX() + 0.5),
					player.getZ() - (this.worldPosition.getZ() + 0.5));
		} else {
			this.arrows.grow(added.getCount());
		}
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
		return true;
	}

	/** One glowstone dust turns one arrow into two spectral arrows. */
	private boolean makeSpectral(final ServerLevel level, final ItemStack dust, final Player player) {
		int made = Math.min(this.arrows.getCount(), dust.getCount());
		if (made <= 0) {
			return false;
		}
		dust.consume(made, player);
		this.arrows.shrink(made);
		this.give(level, new ItemStack(Items.SPECTRAL_ARROW, made * 2), player);
		return true;
	}

	/**
	 * Each potion tips two arrows, as many as the arrows and potions allow (a last
	 * odd arrow uses
	 * a whole potion). The empty bottles come back, and whatever's left over stays.
	 */
	private boolean makeTipped(final ServerLevel level, final ItemStack potion, final Player player) {
		int made = Math.min(this.arrows.getCount(), potion.getCount() * ARROWS_PER_POTION);
		if (made <= 0) {
			return false;
		}
		int potionsUsed = (made + ARROWS_PER_POTION - 1) / ARROWS_PER_POTION;
		ItemStack tipped = new ItemStack(Items.TIPPED_ARROW, made);
		tipped.set(DataComponents.POTION_CONTENTS,
				potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY));
		boolean infinite = player.hasInfiniteMaterials();
		potion.consume(potionsUsed, player);
		this.arrows.shrink(made);
		this.give(level, tipped, player);
		if (!infinite) {
			player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE, potionsUsed),
					Prediction.SERVER_ONLY);
		}
		return true;
	}

	private void give(final ServerLevel level, final ItemStack made, final Player player) {
		int remaining = made.getCount();
		int maxStackSize = made.getMaxStackSize();
		while (remaining > 0) {
			int count = Math.min(remaining, maxStackSize);
			player.getInventory().placeItemBackInInventory(made.copyWithCount(count), Prediction.SERVER_ONLY);
			remaining -= count;
		}
		if (this.arrows.isEmpty()) {
			this.arrows = ItemStack.EMPTY;
		}
		level.playSound(null, this.worldPosition, SoundEvents.VILLAGER_WORK_FLETCHER, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	public void take(final ServerLevel level, final Player player) {
		if (this.arrows.isEmpty()) {
			return;
		}
		player.getInventory().placeItemBackInInventory(this.arrows, Prediction.SERVER_ONLY);
		this.arrows = ItemStack.EMPTY;
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	private void changed(final ServerLevel level, final Player player) {
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing
	// ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.arrows = input.read("Arrows", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.arrowsYaw = input.getFloatOr("ArrowsYaw", 0.0F);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.store("Arrows", ItemStack.OPTIONAL_CODEC, this.arrows);
		output.putFloat("ArrowsYaw", this.arrowsYaw);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(),
				LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.store("Arrows", ItemStack.OPTIONAL_CODEC, this.arrows);
			output.putFloat("ArrowsYaw", this.arrowsYaw);
			return output.buildResult();
		}
	}

	/** If the table is broken, the arrows pop off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.arrows);
		}
	}
}
