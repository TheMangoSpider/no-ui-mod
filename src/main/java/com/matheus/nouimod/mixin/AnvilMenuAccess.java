package com.matheus.nouimod.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Lets the in-world anvil use vanilla's own anvil logic (cost, repair, enchantment rules, using
 * up the inputs, taking levels, wearing the anvil down) instead of a copy of it.
 */
@Mixin(AnvilMenu.class)
public interface AnvilMenuAccess {
	/** How many of the repair material a repair uses up. */
	@Accessor("repairItemCountCost")
	int nouimod$getRepairItemCountCost();

	/** Whether the player can take the result: enough levels (or creative), and it costs something. */
	@Invoker("mayPickup")
	boolean nouimod$mayPickup(Player player, boolean hasItem);

	/** Taking the result: takes the levels, uses up the inputs, and maybe damages the anvil. */
	@Invoker("onTake")
	void nouimod$onTake(Player player, ItemStack result);
}
