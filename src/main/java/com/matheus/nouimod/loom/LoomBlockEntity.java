package com.matheus.nouimod.loom;

import com.google.common.collect.ImmutableList;
import com.matheus.nouimod.registry.ModBlocks;
import com.matheus.nouimod.util.AddedBlockEntities;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BannerPatternTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.slf4j.Logger;

/**
 * Added to vanilla looms (see {@code LoomBlockMixin}): the banner lying on top. Patterns are
 * added by a throwaway vanilla loom menu, so what's allowed (dyes, pattern items, the 6-layer
 * limit) and the result are exactly vanilla's.
 */
public class LoomBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Vanilla's loom won't add a pattern to a banner that already has this many. */
	public static final int MAX_LAYERS = 6;

	private ItemStack banner = ItemStack.EMPTY;
	private ItemStack patternItem = ItemStack.EMPTY;

	public LoomBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.LOOM_ENTITY, pos, state);
	}

	/** The banner on the loom. Don't change it. */
	public ItemStack banner() {
		return this.banner;
	}

	/** The reusable pattern item sitting in the loom, or empty. */
	public ItemStack patternItem() {
		return this.patternItem;
	}

	// ---- What can be done (shared with the client) ---------------------------------------------

	/** A dye the loom takes. */
	public static boolean isDye(final ItemStack stack) {
		return stack.is(ItemTags.LOOM_DYES) && stack.has(DataComponents.DYE);
	}

	/** An item that offers one or more banner patterns in vanilla's loom. */
	public static boolean isPatternItem(final ItemStack stack) {
		return stack.has(DataComponents.PROVIDES_BANNER_PATTERNS);
	}

	/** The pattern item in the player's other hand (a creeper charge, flower charge...), or empty. */
	public static ItemStack patternItem(final Player player) {
		ItemStack offhand = player.getOffhandItem();
		return offhand.has(DataComponents.PROVIDES_BANNER_PATTERNS) ? offhand : ItemStack.EMPTY;
	}

	/** The patterns on offer, in vanilla's loom order: the basic ones, or a pattern item's. */
	public static List<Holder<BannerPattern>> selectablePatterns(final HolderLookup.Provider registries, final ItemStack patternItem) {
		if (!patternItem.isEmpty()) {
			return ImmutableList.copyOf(patternItem.get(DataComponents.PROVIDES_BANNER_PATTERNS));
		}
		return registries.lookupOrThrow(Registries.BANNER_PATTERN).get(BannerPatternTags.NO_ITEM_REQUIRED)
			.<List<Holder<BannerPattern>>>map(ImmutableList::copyOf)
			.orElse(ImmutableList.of());
	}

	public static int layerCount(final ItemStack banner) {
		return banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().size();
	}

	// ---- Changing (server only) ----------------------------------------------------------------

	/** Lays a banner from the hand on the loom, swapping with the one there. */
	public void putBanner(final ServerLevel level, final ItemStack fromHand, final Player player) {
		if (!this.banner.isEmpty()) {
			player.getInventory().placeItemBackInInventory(this.banner, Prediction.SERVER_ONLY);
		}
		this.banner = fromHand.consumeAndReturn(1, player);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	/** Stores one reusable pattern item, returning the previous one to the player. */
	public void putPatternItem(final ServerLevel level, final ItemStack fromHand, final Player player) {
		ItemStack placed = fromHand.consumeAndReturn(1, player);
		if (!this.patternItem.isEmpty()) {
			player.getInventory().placeItemBackInInventory(this.patternItem, Prediction.SERVER_ONLY);
		}
		this.patternItem = placed;
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	public void take(final ServerLevel level, final Player player) {
		if (!this.patternItem.isEmpty()) {
			player.getInventory().placeItemBackInInventory(this.patternItem, Prediction.SERVER_ONLY);
			this.patternItem = ItemStack.EMPTY;
			level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
			this.changed(level, player);
			return;
		}
		if (this.banner.isEmpty()) {
			return;
		}
		player.getInventory().placeItemBackInInventory(this.banner, Prediction.SERVER_ONLY);
		this.banner = ItemStack.EMPTY;
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	/**
	 * Adds {@code pattern} in the held dye's color, like taking the result from the vanilla loom:
	 * one dye is used, the banner gets the new layer, the loom's sound plays. A pattern item in
	 * the other hand offers its patterns (and isn't used up, like vanilla). Returns false if
	 * vanilla wouldn't allow it.
	 */
	public boolean addPattern(final ServerLevel level, final Holder<BannerPattern> pattern, final ItemStack dye, final Player player) {
		if (this.banner.isEmpty() || !isDye(dye)) {
			return false;
		}
		// Never shown, and never closed (closing would hand its items to the player).
		LoomMenu menu = new LoomMenu(0, player.getInventory(), ContainerLevelAccess.create(level, this.worldPosition));
		menu.getBannerSlot().set(this.banner.copy());
		menu.getDyeSlot().set(dye.copyWithCount(1));
		ItemStack selectedPatternItem = this.patternItem.isEmpty() ? patternItem(player) : this.patternItem;
		if (!selectedPatternItem.isEmpty()) {
			menu.getPatternSlot().set(selectedPatternItem.copyWithCount(1));
		}
		int index = menu.getSelectablePatterns().indexOf(pattern);
		if (index < 0 || !menu.clickMenuButton(player, index)) {
			return false;
		}
		Slot result = menu.getResultSlot();
		if (!result.hasItem()) {
			return false;
		}
		ItemStack made = result.getItem().copy();
		result.onTake(player, made); // uses up the banner and dye in the menu, plays the sound
		dye.consume(1, player);
		this.banner = made;
		this.changed(level, player);
		return true;
	}

	private void changed(final ServerLevel level, final Player player) {
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.banner = input.read("Banner", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.patternItem = input.read("PatternItem", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		AddedBlockEntities.redrawOnClient(this);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.store("Banner", ItemStack.OPTIONAL_CODEC, this.banner);
		output.store("PatternItem", ItemStack.OPTIONAL_CODEC, this.patternItem);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.store("Banner", ItemStack.OPTIONAL_CODEC, this.banner);
			output.store("PatternItem", ItemStack.OPTIONAL_CODEC, this.patternItem);
			return output.buildResult();
		}
	}

	/** If the loom is broken, the banner pops off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.banner);
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.patternItem);
		}
	}

	/** Whether {@code stack} can be laid on a loom. */
	public static boolean isBanner(final ItemStack stack) {
		return stack.getItem() instanceof BannerItem;
	}
}
