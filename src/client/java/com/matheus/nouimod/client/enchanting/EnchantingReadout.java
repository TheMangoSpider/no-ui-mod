package com.matheus.nouimod.client.enchanting;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Which enchanting table offer the player is aiming at, so a right-click enchants with it instead
 * of using whatever is behind it (the readout floats in the air, so the game itself doesn't know
 * it's there). Set by the renderer every frame; read by {@code MinecraftUseMixin}.
 */
public final class EnchantingReadout {
	private static @Nullable BlockPos hoveredPos;
	private static int hoveredOption = -1;
	private static long hoveredAt = Long.MIN_VALUE;

	private EnchantingReadout() {
	}

	public static void setHovered(final BlockPos pos, final int option) {
		hoveredPos = pos.immutable();
		hoveredOption = option;
		hoveredAt = gameTime();
	}

	public static void clearHovered(final BlockPos pos) {
		if (pos.equals(hoveredPos)) {
			hoveredPos = null;
			hoveredOption = -1;
		}
	}

	/** The table whose offer the player is aiming at right now, or null. */
	public static @Nullable BlockPos hoveredPos() {
		// The renderer only sets it while it's drawing that readout, so ignore a stale one.
		return gameTime() - hoveredAt <= 1 ? hoveredPos : null;
	}

	public static int hoveredOption() {
		return hoveredOption;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
