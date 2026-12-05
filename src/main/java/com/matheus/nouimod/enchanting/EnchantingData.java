package com.matheus.nouimod.enchanting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * What we add to a vanilla enchanting table (see {@code EnchantingTableBlockEntityMixin}): the
 * item lying on the book, whose it is, the lapis kept in the table, and the 3 offers the
 * vanilla screen would show its owner (sent to clients for the readout).
 */
public final class EnchantingData {
	public static final int OPTIONS = 3;

	/**
	 * One of the 3 offers: the level needed (0 = none), and the hint the vanilla screen gives:
	 * one of the enchantments it'll add, and its level.
	 */
	public record Offer(int cost, Optional<ResourceKey<Enchantment>> clue, int clueLevel) {
		public static final Offer NONE = new Offer(0, Optional.empty(), -1);
		public static final Codec<Offer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("cost").forGetter(Offer::cost),
			ResourceKey.codec(Registries.ENCHANTMENT).optionalFieldOf("clue").forGetter(Offer::clue),
			Codec.INT.fieldOf("level").forGetter(Offer::clueLevel)
		).apply(instance, Offer::new));
	}

	public ItemStack item = ItemStack.EMPTY;
	public ItemStack lapis = ItemStack.EMPTY;
	/** Who put the item on: only they can enchant it or take it, and it goes back to them. */
	public @Nullable UUID owner;
	public final Offer[] offers = {Offer.NONE, Offer.NONE, Offer.NONE};

	public void clearOffers() {
		Arrays.fill(this.offers, Offer.NONE);
	}

	/** Saved with the world. (The offers are worked out again after loading.) */
	public void save(final ValueOutput output) {
		output.store("NoUiItem", ItemStack.OPTIONAL_CODEC, this.item);
		output.store("NoUiLapis", ItemStack.OPTIONAL_CODEC, this.lapis);
		output.storeNullable("NoUiOwner", UUIDUtil.CODEC, this.owner);
	}

	/** Sent to clients: everything, offers included. */
	public void writeSync(final ValueOutput output) {
		this.save(output);
		output.store("NoUiOffers", Offer.CODEC.listOf(), List.of(this.offers));
	}

	public void load(final ValueInput input) {
		this.item = input.read("NoUiItem", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.lapis = input.read("NoUiLapis", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		this.owner = input.read("NoUiOwner", UUIDUtil.CODEC).orElse(null);
		this.clearOffers();
		input.read("NoUiOffers", Offer.CODEC.listOf()).ifPresent(list -> {
			for (int i = 0; i < OPTIONS && i < list.size(); i++) {
				this.offers[i] = list.get(i);
			}
		});
	}
}
