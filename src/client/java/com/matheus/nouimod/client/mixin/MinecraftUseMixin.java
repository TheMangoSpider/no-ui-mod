package com.matheus.nouimod.client.mixin;

import com.matheus.nouimod.client.anvil.AnvilReadout;
import com.matheus.nouimod.client.anvil.AnvilRenameScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right-clicking while aiming at an anvil readout's name line starts typing a new name, instead
 * of using whatever is behind it. (The readout floats in the air, so the game itself doesn't
 * know it's there.)
 */
@Mixin(Minecraft.class)
public abstract class MinecraftUseMixin {
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void nouimod$renameOnAnvil(final CallbackInfo ci) {
		Minecraft minecraft = (Minecraft) (Object) this;
		BlockPos anvil = AnvilReadout.hoveredName();
		if (anvil != null && minecraft.gui.screen() == null) {
			minecraft.gui.setScreen(new AnvilRenameScreen(anvil, AnvilReadout.hoveredNameText()));
			ci.cancel();
		}
	}
}
