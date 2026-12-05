package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.client.anvil.AnvilReadout;
import com.matheus.nouimod.client.anvil.AnvilRenameScreen;
import com.matheus.nouimod.beacon.BeaconInteractions;
import com.matheus.nouimod.client.beacon.BeaconReadout;
import com.matheus.nouimod.brewing.BrewingInteractions;
import com.matheus.nouimod.client.brewing.BrewingAim;
import com.matheus.nouimod.client.loom.LoomPreviews;
import com.matheus.nouimod.loom.LoomInteractions;
import com.matheus.nouimod.client.enchanting.EnchantingReadout;
import com.matheus.nouimod.client.stonecutter.StonecutterHolograms;
import com.matheus.nouimod.enchanting.EnchantingInteractions;
import com.matheus.nouimod.stonecutter.StonecutterInteractions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right-clicks on things we draw floating in the air, which the game itself doesn't know are
 * there, instead of using whatever is behind them:
 * <ul>
 *   <li>an anvil readout's name line starts typing a new name;</li>
 *   <li>a stonecutter's result hologram cuts one (sneaking: the whole stack);</li>
 *   <li>an enchanting table's offer enchants the item on the book with it;</li>
 *   <li>a beacon's power picks it (or unpicks it);</li>
 *   <li>a brewing stand's bottles and floating ingredient (and the stand around them);</li>
 *   <li>a loom's pattern preview adds that pattern to the banner, with the dye in hand.</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftUseMixin {
	/** Vanilla's wait between right-clicks while the button is held (4 ticks = 0.2 seconds). */
	@Shadow
	private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$useFloatingThings(final CallbackInfo ci) {
		Minecraft minecraft = (Minecraft) (Object) this;
		if (minecraft.gui.screen() != null || minecraft.player == null) {
			return;
		}
		BlockPos anvil = AnvilReadout.hoveredName();
		if (anvil != null && NoUiConfig.on(Machine.ANVIL)) {
			minecraft.gui.setScreen(new AnvilRenameScreen(anvil, AnvilReadout.hoveredNameText()));
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
			return;
		}
		BlockPos table = EnchantingReadout.hoveredPos();
		if (table != null && NoUiConfig.on(Machine.ENCHANTING_TABLE) && !minecraft.player.isSpectator()) {
			ClientPlayNetworking.send(new EnchantingInteractions.Enchant(table, EnchantingReadout.hoveredOption()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
			return;
		}
		BeaconReadout.Aim power = BeaconReadout.current();
		if (power != null && NoUiConfig.on(Machine.BEACON) && !minecraft.player.isSpectator()) {
			ClientPlayNetworking.send(new BeaconInteractions.Select(power.pos(), power.secondary(), power.effect()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
			return;
		}
		LoomPreviews.Aim pattern = LoomPreviews.current();
		if (pattern != null && NoUiConfig.on(Machine.LOOM) && !minecraft.player.isSpectator()) {
			ClientPlayNetworking.send(new LoomInteractions.Apply(pattern.pos(), pattern.pattern()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
			return;
		}
		BrewingAim.Aim brewing = BrewingAim.current();
		// Sneaking with something in hand places it against the stand, like any block.
		if (brewing != null && NoUiConfig.on(Machine.BREWING_STAND) && !minecraft.player.isSpectator() && !(minecraft.player.isShiftKeyDown() && !minecraft.player.getMainHandItem().isEmpty())) {
			ClientPlayNetworking.send(new BrewingInteractions.Use(brewing.pos(), brewing.target()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
			return;
		}
		BlockPos stonecutter = StonecutterHolograms.hoveredPos();
		if (stonecutter != null && NoUiConfig.on(Machine.STONECUTTER) && !minecraft.player.isSpectator()) {
			ClientPlayNetworking.send(new StonecutterInteractions.Cut(stonecutter, StonecutterHolograms.hoveredIndex(), minecraft.player.isShiftKeyDown()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			this.rightClickDelay = 4; // vanilla sets this first thing, but we cancel before it gets there
			ci.cancel();
		}
	}
}
