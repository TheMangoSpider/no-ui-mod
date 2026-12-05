package com.matheus.nouimod.client;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Where the player is aiming inside any container we draw items in (chests, barrels, shulker
 * boxes, hoppers, dispensers, droppers, chest boats and minecarts), recorded by the renderers
 * each frame. Used by {@link SlideToTake}.
 */
public final class HoveredItem {
	/**
	 * @param target  which container: its block position, or its entity id
	 * @param slot    which of its slots, or -1 for a gap (aiming into the container between items)
	 */
	public record Key(Object target, int slot) {
	}

	private static @Nullable Key hovered;
	private static long hoveredAt = Long.MIN_VALUE;

	private HoveredItem() {
	}

	/** Aiming at {@code slot} in {@code target}, or with -1, into it between the items. */
	public static void set(final Object target, final int slot) {
		hovered = new Key(target, slot);
		hoveredAt = gameTime();
	}

	/** The player isn't aiming into {@code target} (any more). */
	public static void clear(final Object target) {
		if (hovered != null && hovered.target().equals(target)) {
			hovered = null;
		}
	}

	public static @Nullable Key current() {
		// Only set while that container is drawn, so ignore a stale one.
		return gameTime() - hoveredAt <= 1 ? hovered : null;
	}

	private static long gameTime() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null ? minecraft.level.getGameTime() : 0;
	}
}
