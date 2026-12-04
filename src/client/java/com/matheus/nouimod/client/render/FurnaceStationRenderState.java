package com.matheus.nouimod.client.render;

import com.matheus.nouimod.block.FurnaceStationBlock;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

/** A snapshot of what to draw for one furnace, blast furnace or smoker station this frame. */
public class FurnaceStationRenderState extends BlockEntityRenderState {
	/** Which kind it is, for where the slots sit on the front. */
	public FurnaceStationBlock.Kind kind = FurnaceStationBlock.Kind.FURNACE;
	/** Which way the front faces, and the viewer's up and right when looking at it. */
	public Direction front = Direction.NORTH;
	public Direction top = Direction.UP;
	public Direction right = Direction.WEST;
	/** Input, fuel, result. */
	public final ItemStackRenderState[] items = {new ItemStackRenderState(), new ItemStackRenderState(), new ItemStackRenderState()};
	public final int[] counts = new int[3];
	/** The slot the player is looking at, or -1. */
	public int hoveredSlot = -1;
}
