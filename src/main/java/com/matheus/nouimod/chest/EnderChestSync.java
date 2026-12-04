package com.matheus.nouimod.chest;

import com.matheus.nouimod.NoUiMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps each player's client up to date with their own ender chest items, so open ender chests
 * can show them. Vanilla only sends them while the ender chest screen is open, which never
 * happens now.
 */
public final class EnderChestSync {
	/** A player's 27 ender chest slots. */
	public record Contents(List<ItemStack> items) implements CustomPacketPayload {
		public static final Type<Contents> TYPE = new Type<>(NoUiMod.id("ender_chest_contents"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Contents> CODEC =
			ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(ChestLayout.COLUMNS * ChestLayout.ROWS)).map(Contents::new, Contents::items);

		@Override
		public Type<Contents> type() {
			return TYPE;
		}
	}

	private EnderChestSync() {
	}

	/**
	 * What each player was last sent. Keyed by the player object, which is replaced when they
	 * respawn or rejoin, so those get a fresh send automatically. Weak, so players who leave
	 * are forgotten.
	 */
	private static final Map<ServerPlayer, List<ItemStack>> LAST_SENT = new WeakHashMap<>();

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Contents.TYPE, Contents.CODEC);
		// The ender chest container can't tell us when it changes, so check every tick
		// (27 quick comparisons per player) and send only when something's different.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				sendIfChanged(player);
			}
		});
	}

	private static void sendIfChanged(final ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, Contents.TYPE)) {
			return; // a player without the mod: nothing to show
		}
		PlayerEnderChestContainer enderChest = player.getEnderChestInventory();
		List<ItemStack> last = LAST_SENT.get(player);
		boolean changed = last == null || last.size() != enderChest.getContainerSize();
		for (int slot = 0; !changed && slot < enderChest.getContainerSize(); slot++) {
			changed = !ItemStack.matches(enderChest.getItem(slot), last.get(slot));
		}
		if (!changed) {
			return;
		}
		List<ItemStack> items = new ArrayList<>();
		for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
			items.add(enderChest.getItem(slot).copy()); // copies: the packet is written later, on another thread
		}
		LAST_SENT.put(player, items);
		ServerPlayNetworking.send(player, new Contents(items));
	}
}
