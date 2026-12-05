package com.matheus.nouimod.client.anvil;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * What the anvil readouts share with the rest of the client: which anvil's name line the
 * player is aiming at (so a right-click opens {@link AnvilRenameScreen} instead of using
 * the block behind it), and the rename being typed (so the readout can show it live).
 */
public final class AnvilReadout {
	private static @Nullable BlockPos hoveredName;
	private static long hoveredAt = Long.MIN_VALUE;
	/** The rename being typed, if any. */
	public static @Nullable AnvilRenameScreen editing;

	private AnvilReadout() {
	}

	/** Called by the renderer each frame the player aims at an anvil's name line. */
	public static void setHoveredName(final BlockPos pos, final String currentName) {
		hoveredName = pos;
		hoveredNameText = currentName;
		hoveredAt = gameTime();
	}

	private static String hoveredNameText = "";

	/** The anvil whose name line the player is aiming at right now, or null. */
	public static @Nullable BlockPos hoveredName() {
		// The renderer only sets it while it's drawing that readout, so ignore a stale one.
		return gameTime() - hoveredAt <= 1 ? hoveredName : null;
	}

	public static String hoveredNameText() {
		return hoveredNameText;
	}

	/** Called by the renderer when the player aims away from a name line it set. */
	public static void clearHoveredName(final BlockPos pos) {
		if (pos.equals(hoveredName)) {
			hoveredName = null;
		}
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
