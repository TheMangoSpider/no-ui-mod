package com.matheus.nouimod.client.render;

import net.minecraft.client.renderer.blockentity.state.ChestRenderState;

/** Vanilla's chest snapshot, plus the items standing inside while the lid is open. */
public class ChestItemsRenderState extends ChestRenderState {
	public final StandingItems standing = new StandingItems();
}
