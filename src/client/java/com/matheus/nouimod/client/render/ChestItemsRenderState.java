package com.matheus.nouimod.client.render;

import com.matheus.nouimod.chest.ChestLayout;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

/** Vanilla's chest snapshot, plus the items standing inside while the lid is open. */
public class ChestItemsRenderState extends ChestRenderState {
	public boolean showItems;
	/** The viewer's right when looking at the front. */
	public Direction right = Direction.EAST;
	public final ItemStackRenderState[] items = new ItemStackRenderState[ChestLayout.COLUMNS * ChestLayout.ROWS];
	public final int[] counts = new int[ChestLayout.COLUMNS * ChestLayout.ROWS];
	/** {across, up, out} per slot, from {@link ChestLayout#slotOffset}. */
	public final float[][] offsets = new float[ChestLayout.COLUMNS * ChestLayout.ROWS][];
	/** The slot the player is looking at, or -1. */
	public int hoveredSlot = -1;

	public ChestItemsRenderState() {
		for (int slot = 0; slot < this.items.length; slot++) {
			this.items[slot] = new ItemStackRenderState();
		}
	}
}
