package com.matheus.nouimod.client.vehicle;

import com.matheus.nouimod.chest.VehicleChests;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** Puts an open chest boat's or chest minecart's items, sent by the server, into its client copy, for drawing. */
public final class ClientVehicleChests {
	private ClientVehicleChests() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(VehicleChests.Items.TYPE, (payload, context) -> {
			Entity entity = context.client().level == null ? null : context.client().level.getEntity(payload.entityId());
			if (entity instanceof Container items) {
				for (int slot = 0; slot < items.getContainerSize(); slot++) {
					items.setItem(slot, slot < payload.items().size() ? payload.items().get(slot) : ItemStack.EMPTY);
				}
			}
		});
	}
}
