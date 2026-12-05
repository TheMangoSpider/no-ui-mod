package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import com.matheus.nouimod.chest.VehicleChests;
import com.matheus.nouimod.client.vehicle.VehicleChestAim;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right-clicking an item in an open chest boat's or chest minecart's chest with an empty hand
 * takes it (sneaking: every stack of that item). Only the client knows exactly where the moving chest is drawn, so it says which
 * item ({@link VehicleChests.Take}). A near miss inside the chest does nothing (so the lid
 * doesn't shut on you); everything else is a normal click on the boat or cart.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftVehicleChestMixin {
	/** Vanilla's wait between right-clicks while the button is held (4 ticks = 0.2 seconds). */
	@Shadow
	private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$useVehicleChest(final CallbackInfo ci) {
		Minecraft minecraft = (Minecraft) (Object) this;
		VehicleChestAim.Aim aim = VehicleChestAim.current();
		if (aim == null || minecraft.player == null || minecraft.gui.screen() != null
			|| !minecraft.player.getMainHandItem().isEmpty()) {
			return;
		}
		Machine machine = minecraft.level != null && minecraft.level.getEntity(aim.entityId()) instanceof MinecartChest ? Machine.CHEST_MINECART : Machine.CHEST_BOAT;
		if (!NoUiConfig.on(machine)) {
			return;
		}
		boolean sneaking = minecraft.player.isShiftKeyDown();
		if (aim.slot() >= 0) {
			// Sneaking takes every stack of that item (if that's switched on).
			ClientPlayNetworking.send(new VehicleChests.Take(aim.entityId(), aim.slot(), sneaking && NoUiConfig.on(Machine.SNEAK_TAKE_ALL)));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		} else if (!aim.inside() || sneaking) {
			return; // clicking the outside, or sneaking: a normal click (closes it)
		}
		this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
		ci.cancel();
	}
}
