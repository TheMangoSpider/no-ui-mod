package com.matheus.nouimod.client;

import com.matheus.nouimod.chest.EnderChestSync;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/**
 * This player's own ender chest items, as last sent by the server, for drawing inside open
 * ender chests. Kept here rather than on the player, because the client replaces its player
 * object on respawn and when changing dimension.
 */
public final class ClientEnderChest {
	public static final SimpleContainer ITEMS = new SimpleContainer(27);

	private ClientEnderChest() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(EnderChestSync.Contents.TYPE, (payload, context) -> {
			for (int slot = 0; slot < ITEMS.getContainerSize(); slot++) {
				ITEMS.setItem(slot, slot < payload.items().size() ? payload.items().get(slot) : ItemStack.EMPTY);
			}
		});
		// Don't show one world's (or server's) items in the next.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ITEMS.clearContent());
	}
}
