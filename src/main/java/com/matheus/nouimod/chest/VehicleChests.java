package com.matheus.nouimod.chest;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/**
 * Chest boats and chest minecarts, used without a screen, like chests (see {@link ChestInteractions}):
 * <ul>
 *   <li>Click the chest (a boat's back half, or anywhere on a minecart) to open the lid. The
 *       open chest turns to face you, and its items stand inside like in a chest.</li>
 *   <li>Open: empty hand on an item takes it (sneaking: every stack of it); holding something puts it in; clicking outside
 *       the items, or sneaking, closes it.</li>
 *   <li>A boat's front half is for getting in, as always. Riding one, the inventory key still
 *       shows the boat's chest screen (the chest is behind you).</li>
 *   <li>Both work while moving, like vanilla, where a moving chest minecart's screen can be
 *       opened too: grab things out of a cart as it rolls past.</li>
 * </ul>
 * The boat or cart moves, so which item you're aiming at is worked out by your game, where it
 * knows exactly where the chest is drawn, and sent here as a {@link Take}; this side only checks
 * that you're within reach.
 */
public final class VehicleChests {
	public static final int SLOTS = ChestLayout.COLUMNS * ChestLayout.ROWS;
	private static final int SYNC_INTERVAL = 5;
	/** Every so often the items are sent even if unchanged, for players who just came near. */
	private static final int RESEND_INTERVAL = 40;

	private VehicleChests() {
	}

	/** Taking the item in {@code slot}, worked out by the client; with {@code all}, every stack of that item. */
	public record Take(int entityId, int slot, boolean all) implements CustomPacketPayload {
		public static final Type<Take> TYPE = new Type<>(NoUiMod.id("vehicle_chest_take"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Take> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Take::entityId,
			ByteBufCodecs.VAR_INT, Take::slot,
			ByteBufCodecs.BOOL, Take::all,
			Take::new
		);

		@Override
		public Type<Take> type() {
			return TYPE;
		}
	}

	/** An open chest's items, for drawing. Vanilla never tells clients what's in these. */
	public record Items(int entityId, List<ItemStack> items) implements CustomPacketPayload {
		public static final Type<Items> TYPE = new Type<>(NoUiMod.id("vehicle_chest_items"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Items> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Items::entityId,
			ItemStack.OPTIONAL_LIST_STREAM_CODEC, Items::items,
			Items::new
		);

		@Override
		public Type<Items> type() {
			return TYPE;
		}
	}

	/** What each open chest last sent. Weak, so removed boats and carts are forgotten. */
	private static final Map<Entity, List<ItemStack>> LAST_SENT = new WeakHashMap<>();

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Take.TYPE, Take.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Items.TYPE, Items.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Take.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			Entity entity = player.level().getEntity(payload.entityId());
			Machine machine = entity instanceof MinecartChest ? Machine.CHEST_MINECART : Machine.CHEST_BOAT;
			if (entity instanceof NoUiVehicleChest chest && NoUiConfig.on(machine) && chest.nouimod$isLidOpen() && entity instanceof Container items
				&& !player.isSpectator() && player.isWithinEntityInteractionRange(entity, 2.0)
				&& payload.slot() >= 0 && payload.slot() < Math.min(SLOTS, items.getContainerSize())) {
				if (payload.all() && NoUiConfig.on(Machine.SNEAK_TAKE_ALL)) {
					if (ChestInteractions.takeAll(List.of(items), items.getItem(payload.slot()), player)) {
						playSound(player.level(), entity, SoundEvents.BUNDLE_REMOVE_ONE, 1.0F);
						entity.gameEvent(GameEvent.BLOCK_CHANGE, player);
						sync(entity, items, true);
					} else {
						playSound(player.level(), entity, SoundEvents.BUNDLE_INSERT_FAIL, 1.0F);
					}
				} else {
					take(player.level(), entity, items, payload.slot(), player);
				}
			}
		});
	}

	// ---- Clicks (server) ------------------------------------------------------------------------

	/**
	 * A click on the chest (after the client has already handled clicks on items and near
	 * misses): opens it, puts the held stack in, or closes it.
	 */
	public static InteractionResult use(final Entity entity, final NoUiVehicleChest chest, final Player player, final InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (!(entity.level() instanceof ServerLevel level) || !(entity instanceof Container items)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack held = player.getItemInHand(hand);
		if (!chest.nouimod$isLidOpen()) {
			if (entity instanceof ContainerEntity container) {
				container.unpackChestVehicleLootTable(player); // loot chests fill the first time they're opened
			}
			chest.nouimod$setLid(true, facingToward(entity, player));
			playSound(level, entity, SoundEvents.CHEST_OPEN, 0.5F);
			entity.gameEvent(GameEvent.CONTAINER_OPEN, player);
			PiglinAi.angerNearbyPiglins(level, player, true);
			sync(entity, items, true);
		} else if (!held.isEmpty() && !player.isSecondaryUseActive()) {
			if (!ChestInteractions.insertStack(List.of(items), held, player)) {
				playSound(level, entity, SoundEvents.BUNDLE_INSERT_FAIL, 1.0F);
			} else {
				playSound(level, entity, SoundEvents.BUNDLE_INSERT, 1.0F);
				entity.gameEvent(GameEvent.BLOCK_CHANGE, player);
				sync(entity, items, true);
			}
		} else {
			chest.nouimod$setLid(false, chest.nouimod$chestFacing());
			playSound(level, entity, SoundEvents.CHEST_CLOSE, 0.5F);
			entity.gameEvent(GameEvent.CONTAINER_CLOSE, player);
			LAST_SENT.remove(entity);
		}
		return InteractionResult.SUCCESS;
	}

	private static void take(final ServerLevel level, final Entity entity, final Container items, final int slot, final Player player) {
		ItemStack taken = items.removeItemNoUpdate(slot);
		if (taken.isEmpty()) {
			return;
		}
		items.setChanged();
		ChestInteractions.addToMainInventory(player, taken);
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		playSound(level, entity, SoundEvents.BUNDLE_REMOVE_ONE, 1.0F);
		entity.gameEvent(GameEvent.BLOCK_CHANGE, player);
		sync(entity, items, true);
	}

	private static void playSound(final ServerLevel level, final Entity entity, final SoundEvent sound, final float volume) {
		level.playSound(null, entity.getX(), entity.getY() + 0.5, entity.getZ(), sound, SoundSource.NEUTRAL, volume, level.getRandom().nextFloat() * 0.1F + 0.9F);
	}

	// ---- Which way it faces -----------------------------------------------------------------------

	/** The chest turns to face whoever opens it: in the boat's own terms for a boat, in the world for a minecart. */
	private static Direction facingToward(final Entity entity, final Player player) {
		Vec3 toPlayer = player.getEyePosition().subtract(entity.position());
		if (entity instanceof MinecartChest) {
			return Direction.getApproximateNearest(toPlayer.x, 0.0, toPlayer.z);
		}
		return boatChestFacing(entity.getYRot(), toPlayer);
	}

	/**
	 * A boat's chest is drawn as a chest block whose x points to the boat's right and whose z
	 * points to its back (see the client's {@code VehicleChestDrawing}). This is the side of
	 * that block facing {@code toPlayer}.
	 */
	public static Direction boatChestFacing(final float yRot, final Vec3 toPlayer) {
		double angle = Math.toRadians(yRot);
		Vec3 right = new Vec3(-Math.cos(angle), 0.0, -Math.sin(angle));
		Vec3 back = new Vec3(Math.sin(angle), 0.0, -Math.cos(angle));
		return Direction.getApproximateNearest(toPlayer.dot(right), 0.0, toPlayer.dot(back));
	}

	/** Whether a click on a boat at {@code location} hit its back half, where the chest is. */
	public static boolean isBoatBackHalf(final Entity boat, final Vec3 location) {
		// The click's location is usually relative to the boat; accept a world position too.
		Vec3 relative = location.lengthSqr() > 9.0 ? location.subtract(boat.position()) : location;
		double angle = Math.toRadians(boat.getYRot());
		Vec3 forward = new Vec3(-Math.sin(angle), 0.0, Math.cos(angle));
		return relative.dot(forward) < 0.0;
	}

	// ---- Sending the items ------------------------------------------------------------------------

	/** Called every tick from the mixins (server and client). */
	public static void serverTick(final Entity entity, final NoUiVehicleChest chest) {
		if (!(entity.level() instanceof ServerLevel) || !chest.nouimod$isLidOpen() || !(entity instanceof Container items)) {
			return;
		}
		if (entity.tickCount % SYNC_INTERVAL == 0) {
			sync(entity, items, entity.tickCount % RESEND_INTERVAL == 0);
		}
	}

	/** Sends the items to everyone near, if they changed (hoppers, other players) or {@code force}. */
	private static void sync(final Entity entity, final Container items, final boolean force) {
		List<ItemStack> last = LAST_SENT.get(entity);
		boolean changed = force || last == null;
		for (int slot = 0; !changed && slot < SLOTS; slot++) {
			changed = !ItemStack.matches(items.getItem(slot), last.get(slot));
		}
		if (!changed) {
			return;
		}
		List<ItemStack> copies = new ArrayList<>(SLOTS);
		for (int slot = 0; slot < SLOTS; slot++) {
			copies.add(slot < items.getContainerSize() ? items.getItem(slot).copy() : ItemStack.EMPTY);
		}
		LAST_SENT.put(entity, copies);
		Items payload = new Items(entity.getId(), copies);
		for (ServerPlayer player : PlayerLookup.tracking(entity)) {
			if (ServerPlayNetworking.canSend(player, Items.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
