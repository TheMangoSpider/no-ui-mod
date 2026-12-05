package com.matheus.nouimod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * Vanilla's "fixed" item display (the one item frames use) shows an item's front toward -z.
 * Our renderers set the pose up with +z as the way an item should face (out of a block face,
 * toward the viewer, up out of a table), so without this you'd see the item's back: mirrored.
 */
public final class FacingItems {
	private FacingItems() {
	}

	/** Call right before drawing an item: turns it so its front faces +z (its top stays up). */
	public static void faceFront(final PoseStack poseStack) {
		poseStack.rotate(Axis.YP, (float) Math.PI);
	}
}
