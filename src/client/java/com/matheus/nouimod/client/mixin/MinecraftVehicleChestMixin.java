package com.matheus.nouimod.client.mixin;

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
 * takes it. Only the client knows exactly where the moving chest is drawn, so it says which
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
			|| !minecraft.player.getMainHandItem().isEmpty() || minecraft.player.isShiftKeyDown()) {
			return;
		}
		if (aim.slot() >= 0) {
			ClientPlayNetworking.send(new VehicleChests.Take(aim.entityId(), aim.slot()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		} else if (!aim.inside()) {
			return; // clicking the outside: a normal click (closes it)
		}
		this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
		ci.cancel();
	}
}
