package com.matheus.nouimod.cartography;

import com.matheus.nouimod.util.AddedBlockEntities;
import com.matheus.nouimod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * Added to vanilla cartography tables (see {@code CartographyTableBlockMixin}): the map laid
 * out on top. It stays there while you work on it: paper zooms it out, a glass pane locks it,
 * an empty map makes you a copy. All done by a throwaway vanilla cartography menu, so what's
 * allowed and what comes out are exactly vanilla's.
 */
public class CartographyTableBlockEntity extends BlockEntity {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** How far away players get sent the map's picture (like a map in an item frame). */
	private static final double SYNC_DISTANCE = 64.0;
	private static final int SYNC_INTERVAL = 10;
	/** How close a player has to be for the map on the table to fill in around them. */
	private static final double DRAW_DISTANCE = 8.0;

	private ItemStack map = ItemStack.EMPTY;

	public CartographyTableBlockEntity(final BlockPos pos, final BlockState state) {
		super(ModBlocks.CARTOGRAPHY_TABLE_ENTITY, pos, state);
	}

	/** The map on the table. Don't change it. */
	public ItemStack map() {
		return this.map;
	}

	// ---- Changing (server only) --------------------------------------------------------------

	/** Lays a map from the hand on the table, swapping with the one there. */
	public void putMap(final ServerLevel level, final ItemStack fromHand, final Player player) {
		if (!this.map.isEmpty()) {
			player.getInventory().placeItemBackInInventory(this.map, Prediction.SERVER_ONLY);
		}
		this.map = fromHand.consumeAndReturn(1, player);
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	public void take(final ServerLevel level, final Player player) {
		if (this.map.isEmpty()) {
			return;
		}
		player.getInventory().placeItemBackInInventory(this.map, Prediction.SERVER_ONLY);
		this.map = ItemStack.EMPTY;
		level.playSound(null, this.worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
		this.changed(level, player);
	}

	/**
	 * Uses one paper, glass pane or empty map from the hand on the map, like the vanilla screen.
	 * The map stays on the table (zoomed out or locked); a copy goes to the player.
	 * Returns false if vanilla wouldn't allow it (say the map is already zoomed out all the way).
	 */
	public boolean work(final ServerLevel level, final ItemStack fromHand, final Player player) {
		if (this.map.isEmpty()) {
			return false;
		}
		// Never shown, and never closed (closing would hand its items to the player).
		CartographyTableMenu menu = new CartographyTableMenu(0, player.getInventory(), ContainerLevelAccess.create(level, this.worldPosition));
		Slot mapSlot = menu.getSlot(CartographyTableMenu.MAP_SLOT);
		Slot toolSlot = menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT);
		if (!toolSlot.mayPlace(fromHand)) {
			return false;
		}
		mapSlot.set(this.map.copy());
		toolSlot.set(fromHand.copyWithCount(1));
		Slot resultSlot = menu.getSlot(CartographyTableMenu.RESULT_SLOT);
		if (!resultSlot.hasItem()) {
			return false;
		}
		ItemStack result = resultSlot.getItem().copy();
		resultSlot.onTake(player, result); // uses up the inputs, zooms or locks the map, plays the sound
		fromHand.consume(1, player);
		this.map = result.copyWithCount(1);
		if (result.getCount() > 1) {
			player.getInventory().placeItemBackInInventory(result.copyWithCount(result.getCount() - 1), Prediction.SERVER_ONLY);
		}
		this.changed(level, player);
		return true;
	}

	private void changed(final ServerLevel level, final Player player) {
		level.gameEvent(GameEvent.BLOCK_CHANGE, this.worldPosition, GameEvent.Context.of(player, this.getBlockState()));
		this.setChanged();
		level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
	}

	// ---- Ticking (server) ---------------------------------------------------------------------

	/**
	 * Every tick, the map gets drawn in around the nearest player close to the table, exactly as
	 * if they were holding it (so a freshly zoomed-out map fills in like it does in your hand).
	 *
	 * <p>Players only get a map's picture while they hold it or see it in an item frame, so every
	 * so often this also sends it to players near the table, the same way item frames do.
	 */
	public static void serverTick(final Level level, final BlockPos pos, final BlockState state, final CartographyTableBlockEntity table) {
		if (!(level instanceof ServerLevel serverLevel) || table.map.isEmpty() || !(table.map.getItem() instanceof MapItem mapItem)) {
			return;
		}
		MapId id = table.map.get(DataComponents.MAP_ID);
		MapItemSavedData data = MapItem.getSavedData(table.map, level);
		if (id == null || data == null) {
			return;
		}
		Vec3 centre = Vec3.atCenterOf(pos);
		Player drawer = level.getNearestPlayer(centre.x, centre.y, centre.z, DRAW_DISTANCE, false);
		if (drawer != null && !drawer.isSpectator()) {
			mapItem.update(level, drawer, data); // does nothing for locked maps or maps of another dimension, like vanilla
		}
		if (Math.floorMod(level.getGameTime() + pos.hashCode(), SYNC_INTERVAL) != 0) {
			return;
		}
		for (ServerPlayer player : serverLevel.players()) {
			if (player.distanceToSqr(centre) > SYNC_DISTANCE * SYNC_DISTANCE) {
				continue;
			}
			data.getHoldingPlayer(player);
			Packet<?> packet = data.getUpdatePacket(id, player);
			if (packet != null) {
				player.connection.send(packet);
			}
		}
	}

	// ---- Saving and syncing ---------------------------------------------------------------

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.map = input.read("Map", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		AddedBlockEntities.redrawOnClient(this);
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.store("Map", ItemStack.OPTIONAL_CODEC, this.map);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.store("Map", ItemStack.OPTIONAL_CODEC, this.map);
			return output.buildResult();
		}
	}

	/** If the table is broken, the map pops off. */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		if (this.level != null) {
			Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.map);
		}
	}
}
