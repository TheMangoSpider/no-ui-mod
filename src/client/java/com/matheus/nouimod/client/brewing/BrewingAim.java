package com.matheus.nouimod.client.brewing;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * What on a brewing stand the player is aiming at: a bottle (0-2), the floating ingredient (3),
 * or just the stand (-1). The bottles and the ingredient are outside the block's thin shape, so
 * the renderer works this out each frame and {@code MinecraftUseMixin} sends the click.
 */
public final class BrewingAim {
	public record Aim(BlockPos pos, int target) {
	}

	private static @Nullable Aim aim;
	private static long aimedAt = Long.MIN_VALUE;

	private BrewingAim() {
	}

	public static void set(final Aim newAim) {
		aim = newAim;
		aimedAt = gameTime();
	}

	public static void clear(final BlockPos pos) {
		if (aim != null && aim.pos().equals(pos)) {
			aim = null;
		}
	}

	public static @Nullable Aim current() {
		return gameTime() - aimedAt <= 1 ? aim : null;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
