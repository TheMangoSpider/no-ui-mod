package com.matheus.nouimod.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla's wait between right-clicks while the button is held (see {@code SlideToTake}). */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Accessor("rightClickDelay")
	int nouimod$getRightClickDelay();

	@Accessor("rightClickDelay")
	void nouimod$setRightClickDelay(int delay);
}
