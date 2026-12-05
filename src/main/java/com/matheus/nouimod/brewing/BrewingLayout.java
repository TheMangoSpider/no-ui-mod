package com.matheus.nouimod.brewing;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where things are on a brewing stand, in blocks from its corner: the 3 bottles hanging off its
 * arms (as vanilla's model draws them) and the ingredient floating above the rod.
 */
public final class BrewingLayout {
	private static final double PX = 1.0 / 16.0;
	/** Slots, like vanilla's: 0-2 bottles, 3 ingredient, 4 fuel. */
	public static final int INGREDIENT = 3;
	public static final int FUEL = 4;

	/** Bottle centres, in pixels: east, north-west, south-west (the model's arms, 6.5 pixels out). */
	private static final double[][] BOTTLES = {{14.5, 6.0, 8.0}, {3.4, 6.0, 3.4}, {3.4, 6.0, 12.6}};
	/** Half the size of the area around a bottle that counts as clicking it, in pixels. */
	private static final double BOTTLE_HALF_WIDTH = 2.6;
	private static final double BOTTLE_HALF_HEIGHT = 4.6;

	/** The ingredient's centre height (the rod's top is at 14 pixels). */
	public static final double INGREDIENT_HEIGHT = 1.1;
	public static final float INGREDIENT_SIZE = 0.3F;
	/** While brewing the ingredient dissolves: it dips this far and shrinks to this fraction of its size by the end. */
	public static final double INGREDIENT_SINK = 0.12;
	public static final float DISSOLVED_SCALE = 0.15F;
	/** How far into dissolving it jumps the moment brewing starts, so you can see it begin. */
	public static final float BREW_START = 0.2F;

	private BrewingLayout() {
	}

	public static Vec3 bottleCentre(final int slot) {
		double[] c = BOTTLES[slot];
		return new Vec3(c[0] * PX, c[1] * PX, c[2] * PX);
	}

	public static AABB bottleBox(final int slot) {
		Vec3 c = bottleCentre(slot);
		return new AABB(c.x - BOTTLE_HALF_WIDTH * PX, c.y - BOTTLE_HALF_HEIGHT * PX, c.z - BOTTLE_HALF_WIDTH * PX,
			c.x + BOTTLE_HALF_WIDTH * PX, c.y + BOTTLE_HALF_HEIGHT * PX, c.z + BOTTLE_HALF_WIDTH * PX);
	}

	public static AABB ingredientBox() {
		double half = INGREDIENT_SIZE / 2.0 + PX;
		return new AABB(0.5 - half, INGREDIENT_HEIGHT - INGREDIENT_SINK - half, 0.5 - half, 0.5 + half, INGREDIENT_HEIGHT + half, 0.5 + half);
	}

	/** Everything that counts as clicking the brewing stand: its block, and the ingredient above it. */
	public static AABB standBox() {
		return new AABB(0.0, 0.0, 0.0, 1.0, INGREDIENT_HEIGHT + INGREDIENT_SIZE / 2.0 + PX, 1.0);
	}
}
