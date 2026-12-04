package com.matheus.nouimod.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

/**
 * A snapshot of what to draw for one crafting station this frame.
 * Minecraft fills it from the block entity ("extract"), then draws from it ("submit").
 */
public class CraftingStationRenderState extends BlockEntityRenderState {
	public Direction facing = Direction.NORTH;
	/** The 9 grid cells, row by row. */
	public final List<ItemStackRenderState> cells = new ArrayList<>();
	/** How many items are in each cell; the number is shown when it's more than 1. */
	public final int[] counts = new int[9];
	/** The cell the player is looking at (0-8), or -1. */
	public int hoveredCell = -1;
	/** Game time in ticks, including the fraction of the current tick, for the bob and spin. */
	public float time;

	/** The result, floating above. */
	public final ResultHologram.State hologram = new ResultHologram.State();
}
