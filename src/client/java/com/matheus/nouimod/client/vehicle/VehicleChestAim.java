package com.matheus.nouimod.client.vehicle;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Which item in an open chest boat's or chest minecart's chest the player is aiming at, worked
 * out each frame while drawing it (see {@link VehicleChestDrawing}), for {@code MinecraftVehicleChestMixin}
 * to act on a right-click.
 */
public final class VehicleChestAim {
	/**
	 * @param slot    the item aimed at, or -1
	 * @param inside  whether the aim goes into the chest at all (a near miss shouldn't close it)
	 */
	public record Aim(int entityId, int slot, boolean inside) {
	}

	private static @Nullable Aim aim;
	private static long aimedAt = Long.MIN_VALUE;

	private VehicleChestAim() {
	}

	public static void set(final int entityId, final int slot, final boolean inside) {
		aim = new Aim(entityId, slot, inside);
		aimedAt = gameTime();
	}

	public static void clear(final int entityId) {
		if (aim != null && aim.entityId() == entityId) {
			aim = null;
		}
	}

	/** What the player is aiming at right now, or null. */
	public static @Nullable Aim current() {
		// Only set while that chest is being drawn, so ignore a stale one.
		return gameTime() - aimedAt <= 1 ? aim : null;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
