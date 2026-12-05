package com.matheus.nouimod.brewing;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.config.SwitchedOff;
import com.matheus.nouimod.NoUiMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * What clicking a brewing stand does, instead of opening its screen.
 * <ul>
 *   <li>Blaze powder: into the fuel, which the yellow rod in the middle shows. Extra powder is
 *       stored there too (once the fuel slot is full, more goes in as the ingredient).</li>
 *   <li>A bottle (water, a potion, an empty one): hung on the first free arm, one at a time.</li>
 *   <li>A brewing ingredient: floats above the stand, the whole stack.</li>
 *   <li>Empty hand on a bottle or the ingredient: take it back. Sneaking, anywhere: take the
 *       stored blaze powder back.</li>
 * </ul>
 * The bottles and the floating ingredient are outside the block's thin shape, so the client works
 * out what's aimed at and sends a {@link Use}. Brewing itself is vanilla's, untouched.
 */
public final class BrewingInteractions {
	private BrewingInteractions() {
	}

	/** A click on the brewing stand: {@code target} is a bottle (0-2), the ingredient (3), or -1 for neither. */
	public record Use(BlockPos pos, int target) implements CustomPacketPayload {
		public static final Type<Use> TYPE = new Type<>(NoUiMod.id("brewing_use"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Use::pos,
			ByteBufCodecs.VAR_INT, Use::target,
			Use::new
		);

		@Override
		public Type<Use> type() {
			return TYPE;
		}
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Use.TYPE, Use.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Use.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (SwitchedOff.off(Machine.BREWING_STAND) || player.isSpectator() || !player.isWithinBlockInteractionRange(payload.pos(), 2.0)) {
				return;
			}
			if (player.level().getBlockEntity(payload.pos()) instanceof BrewingStandBlockEntity stand) {
				use(player.level(), payload.pos(), stand, player, payload.target());
			}
		});
	}

	/** Called from {@code BrewingStandBlockMixin}, for clicks that land on the block itself. */
	public static InteractionResult useOnBlock(final Level level, final BlockPos pos, final Player player) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand) {
			use(serverLevel, pos, stand, player, -1);
		}
		return InteractionResult.SUCCESS;
	}

	private static void use(final ServerLevel level, final BlockPos pos, final BrewingStandBlockEntity stand, final Player player, final int target) {
		ItemStack held = player.getMainHandItem();
		if (!held.isEmpty()) {
			if (insert(stand, held, player)) {
				level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0F, 1.0F);
				level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
			} else {
				level.playSound(null, pos, SoundEvents.BUNDLE_INSERT_FAIL, SoundSource.BLOCKS, 1.0F, 1.0F);
			}
			return;
		}
		int slot = target >= 0 && target <= BrewingLayout.INGREDIENT ? target : player.isSecondaryUseActive() ? BrewingLayout.FUEL : -1;
		if (slot < 0 || stand.getItem(slot).isEmpty()) {
			return;
		}
		ItemStack taken = stand.removeItemNoUpdate(slot);
		stand.setChanged();
		player.getInventory().placeItemBackInInventory(taken, Prediction.SERVER_ONLY);
		level.playSound(null, pos, SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
	}

	/**
	 * Puts the held item where vanilla's screen would allow it: fuel first (until the fuel slot
	 * is full), then the ingredient, then a free bottle arm. Returns whether anything went in.
	 */
	private static boolean insert(final BrewingStandBlockEntity stand, final ItemStack held, final Player player) {
		ItemStack ingredient = stand.getItem(BrewingLayout.INGREDIENT);
		boolean alreadyIngredient = !ingredient.isEmpty() && ItemStack.isSameItemSameComponents(ingredient, held);
		if (!alreadyIngredient && stand.canPlaceItem(BrewingLayout.FUEL, held) && fill(stand, BrewingLayout.FUEL, held, player)) {
			return true;
		}
		if (stand.canPlaceItem(BrewingLayout.INGREDIENT, held) && fill(stand, BrewingLayout.INGREDIENT, held, player)) {
			return true;
		}
		for (int bottle = 0; bottle < BrewingLayout.INGREDIENT; bottle++) {
			if (stand.getItem(bottle).isEmpty() && stand.canPlaceItem(bottle, held)) {
				stand.setItem(bottle, held.consumeAndReturn(1, player));
				stand.setChanged();
				return true;
			}
		}
		return false;
	}

	/** Moves as much of the held stack into {@code slot} as fits (an empty slot, or the same item). */
	private static boolean fill(final BrewingStandBlockEntity stand, final int slot, final ItemStack held, final Player player) {
		ItemStack inSlot = stand.getItem(slot);
		if (inSlot.isEmpty()) {
			stand.setItem(slot, held.consumeAndReturn(Math.min(held.getCount(), stand.getMaxStackSize(held)), player));
		} else if (ItemStack.isSameItemSameComponents(inSlot, held)) {
			int room = Math.min(inSlot.getMaxStackSize(), stand.getMaxStackSize()) - inSlot.getCount();
			if (room <= 0) {
				return false;
			}
			inSlot.grow(held.consumeAndReturn(room, player).getCount());
		} else {
			return false;
		}
		stand.setChanged();
		return true;
	}
}
