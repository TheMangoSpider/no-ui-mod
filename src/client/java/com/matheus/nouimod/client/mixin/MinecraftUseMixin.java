package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.anvil.AnvilReadout;
import com.matheus.nouimod.client.anvil.AnvilRenameScreen;
import com.matheus.nouimod.client.stonecutter.StonecutterHolograms;
import com.matheus.nouimod.stonecutter.StonecutterInteractions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right-clicks on things we draw floating in the air, which the game itself doesn't know are
 * there, instead of using whatever is behind them:
 * <ul>
 *   <li>an anvil readout's name line starts typing a new name;</li>
 *   <li>a stonecutter's result hologram cuts one (sneaking: the whole stack).</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftUseMixin {
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$useFloatingThings(final CallbackInfo ci) {
		Minecraft minecraft = (Minecraft) (Object) this;
		if (minecraft.gui.screen() != null || minecraft.player == null) {
			return;
		}
		BlockPos anvil = AnvilReadout.hoveredName();
		if (anvil != null) {
			minecraft.gui.setScreen(new AnvilRenameScreen(anvil, AnvilReadout.hoveredNameText()));
			ci.cancel();
			return;
		}
		BlockPos stonecutter = StonecutterHolograms.hoveredPos();
		if (stonecutter != null && !minecraft.player.isSpectator()) {
			ClientPlayNetworking.send(new StonecutterInteractions.Cut(stonecutter, StonecutterHolograms.hoveredIndex(), minecraft.player.isShiftKeyDown()));
			minecraft.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			ci.cancel();
		}
	}
}
