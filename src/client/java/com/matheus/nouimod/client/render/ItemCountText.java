package com.matheus.nouimod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.AABB;

/** Draws a stack size in an item's bottom-right corner, white with a shadow, like the inventory does. */
public final class ItemCountText {
	private ItemCountText() {
	}

	/**
	 * How far the item's model sticks out in front of its centre, in blocks. Flat items are
	 * paper-thin; block items are little cubes.
	 */
	public static float frontDepth(final ItemStackRenderState item, final float itemScale) {
		AABB box = item.getModelBoundingBox();
		return (float) Math.max(Math.abs(box.minZ), Math.abs(box.maxZ)) * itemScale;
	}

	/**
	 * Expects the pose to be at the item's centre, facing +z with its top toward +y, before the
	 * item's own scale. {@code itemScale} is that scale, so the text can match the item's size:
	 * one font pixel = one pixel of the item's 16x16 sprite, same as in the inventory.
	 */
	public static void submit(
		final PoseStack poseStack,
		final SubmitNodeCollector collector,
		final Font font,
		final ItemStackRenderState item,
		final int count,
		final float itemScale,
		final int lightCoords
	) {
		// Sit just in front of the item, so block items (which stick out) don't hide it.
		float front = frontDepth(item, itemScale) + 1.0F / 512.0F;
		float textScale = itemScale / 16.0F;
		String text = String.valueOf(count);
		poseStack.pushPose();
		poseStack.translate(0.0F, 0.0F, front);
		poseStack.scale(textScale, -textScale, textScale); // text is drawn with y going down
		// Same spot as the inventory: right edge 1px past the sprite, top 1px below its middle.
		collector.submitText(
			poseStack, 9 - font.width(text), 1, FormattedCharSequence.forward(text, Style.EMPTY),
			true, Font.DisplayMode.NORMAL, lightCoords, 0xFFFFFFFF, 0, 0
		);
		poseStack.popPose();
	}
}
