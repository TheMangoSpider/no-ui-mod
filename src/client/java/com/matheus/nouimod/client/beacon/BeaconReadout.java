package com.matheus.nouimod.client.beacon;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import org.jspecify.annotations.Nullable;

/**
 * Which power in a beacon's readout the player is aiming at, so a right-click picks it instead
 * of using whatever is behind (the readout floats in the air, so the game doesn't know it's
 * there). Set by the renderer every frame; read by {@code MinecraftUseMixin}.
 */
public final class BeaconReadout {
	/** A power in one column of one beacon's readout. */
	public record Aim(BlockPos pos, boolean secondary, Holder<MobEffect> effect) {
	}

	private static @Nullable Aim aim;
	private static long aimedAt = Long.MIN_VALUE;

	private BeaconReadout() {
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
