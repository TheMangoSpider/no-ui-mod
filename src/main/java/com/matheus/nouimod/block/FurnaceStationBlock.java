package com.matheus.nouimod.block;

import com.matheus.nouimod.block.entity.FurnaceStationBlockEntity;
import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A furnace, blast furnace or smoker with no screen. The front is the UI: each kind has its
 * input, fuel and result spots laid out over the openings in its texture (see {@link Kind}).
 * <ul>
 *   <li>Right-click the front with an item: put the stack in the spot you clicked.</li>
 *   <li>Right-click the front with an empty hand: take back what's in that spot.</li>
 * </ul>
 * Unlike the vanilla ones it can face any of the 6 directions, like a piston, so you can
 * use one above or below you.
 */
public class FurnaceStationBlock extends BaseEntityBlock {
	/** Which way the front faces, and which way the top of the front texture points. */
	public static final EnumProperty<FrontAndTop> ORIENTATION = BlockStateProperties.ORIENTATION;
	/** Must be vanilla's own property: the vanilla furnace code we reuse sets it. */
	public static final BooleanProperty LIT = AbstractFurnaceBlock.LIT;

	/**
	 * What each kind cooks, and where its 3 spots sit on the front, in texture pixels
	 * (0-16, x to the right, y down), as {input, fuel, result} {x, y} centres.
	 */
	public enum Kind {
		/**
		 * The texture has a top and a bottom opening (both spanning x 3-13): smelt in the top,
		 * fuel in the bottom, a bit left of centre to leave room for the result on the right,
		 * like in the furnace UI.
		 */
		FURNACE(RecipeType.SMELTING, new float[][] {{6.0F, 5.0F}, {6.0F, 13.0F}, {11.5F, 9.0F}}),
		/** Fuel and smelt side by side over the vent (x 4-12, y 7-12), result above it. */
		BLAST_FURNACE(RecipeType.BLASTING, new float[][] {{10.0F, 9.5F}, {6.0F, 9.5F}, {8.0F, 4.5F}}),
		/**
		 * Smelt and result side by side over the opening near the top (x 4-12, y 4-7), fuel in
		 * the dark part below it, where the fire shows in the lit texture.
		 */
		SMOKER(RecipeType.SMOKING, new float[][] {{6.0F, 5.5F}, {8.0F, 12.0F}, {10.0F, 5.5F}});

		public final RecipeType<? extends AbstractCookingRecipe> recipeType;
		private final float[][] slotPixels;

		Kind(final RecipeType<? extends AbstractCookingRecipe> recipeType, final float[][] slotPixels) {
			this.recipeType = recipeType;
			this.slotPixels = slotPixels;
		}

		/** A slot's centre on the front, in texture pixels from the left edge. */
		public float slotX(final int slot) {
			return this.slotPixels[slot][0];
		}

		/** A slot's centre on the front, in texture pixels from the top edge. */
		public float slotY(final int slot) {
			return this.slotPixels[slot][1];
		}
	}

	private final Kind kind;

	public FurnaceStationBlock(final Kind kind, final Properties properties) {
		super(properties);
		this.kind = kind;
		this.registerDefaultState(this.stateDefinition.any().setValue(ORIENTATION, FrontAndTop.NORTH_UP).setValue(LIT, false));
	}

	public Kind kind() {
		return this.kind;
	}

	/** The kind of station a block state belongs to. */
	public static Kind kindOf(final BlockState state) {
		return ((FurnaceStationBlock) state.getBlock()).kind;
	}

	@Override
	protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ORIENTATION, LIT);
	}

	/**
	 * Faces the player, like a piston. When it faces up or down, the texture is turned so it
	 * reads the right way up from where they're standing (same as the vanilla Crafter).
	 */
	@Override
	public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
		Direction front = context.getNearestLookingDirection().getOpposite();
		Direction top = switch (front) {
			case DOWN -> context.getHorizontalDirection().getOpposite();
			case UP -> context.getHorizontalDirection();
			default -> Direction.UP;
		};
		return this.defaultBlockState().setValue(ORIENTATION, FrontAndTop.fromFrontAndTop(front, top));
	}

	@Override
	protected BlockState rotate(final BlockState state, final Rotation rotation) {
		return state.setValue(ORIENTATION, rotation.rotation().rotate(state.getValue(ORIENTATION)));
	}

	@Override
	protected BlockState mirror(final BlockState state, final Mirror mirror) {
		return state.setValue(ORIENTATION, mirror.rotation().rotate(state.getValue(ORIENTATION)));
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new FurnaceStationBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(final Level level, final BlockState state, final BlockEntityType<T> type) {
		// Smelting only happens on the server; the client just draws what it's sent.
		return level instanceof ServerLevel ? createTickerHelper(type, ModBlocks.FURNACE_STATION_ENTITY, FurnaceStationBlockEntity::tick) : null;
	}

	// ---- Using it -----------------------------------------------------------------------------

	@Override
	protected InteractionResult useItemOn(
		final ItemStack itemStack,
		final BlockState state,
		final Level level,
		final BlockPos pos,
		final Player player,
		final InteractionHand hand,
		final BlockHitResult hitResult
	) {
		if (!NoUiConfig.on(Machine.SMELTERS)) {
			if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof FurnaceStationBlockEntity furnace) {
				serverPlayer.openMenu(furnace);
			}
			return InteractionResult.SUCCESS;
		}
		if (itemStack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		int slot = slotAt(state, pos, hitResult);
		if (slot < 0) {
			// Not the front: act like a normal block (e.g. place a block against it).
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof FurnaceStationBlockEntity furnace) {
			furnace.insert(serverLevel, slot, itemStack, player);
		}
		// Swallow the click even if nothing fit, so we don't place a block on the front by accident.
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hitResult) {
		if (!NoUiConfig.on(Machine.SMELTERS)) {
			if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof FurnaceStationBlockEntity furnace) {
				serverPlayer.openMenu(furnace);
			}
			return InteractionResult.SUCCESS;
		}
		int slot = slotAt(state, pos, hitResult);
		if (slot < 0 || !(level.getBlockEntity(pos) instanceof FurnaceStationBlockEntity furnace) || furnace.getItem(slot).isEmpty()) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			furnace.take(serverLevel, slot, player);
		}
		return InteractionResult.SUCCESS;
	}

	// ---- Where on the front -------------------------------------------------------------------

	/** The viewer's right when looking at the front. */
	public static Direction rightOf(final FrontAndTop orientation) {
		Vec3i right = orientation.top().getUnitVec3i().cross(orientation.front().getUnitVec3i());
		return Direction.getNearest(right, Direction.NORTH);
	}

	/**
	 * Which slot a click on the front landed on, or -1 if it wasn't on the front: whichever
	 * spot's centre is closest to where the click landed.
	 */
	public static int slotAt(final BlockState state, final BlockPos pos, final BlockHitResult hitResult) {
		FrontAndTop orientation = state.getValue(ORIENTATION);
		if (hitResult.getDirection() != orientation.front()) {
			return -1;
		}
		Vec3 fromCentre = hitResult.getLocation().subtract(Vec3.atCenterOf(pos));
		Vec3i right = rightOf(orientation).getUnitVec3i();
		Vec3i up = orientation.top().getUnitVec3i();
		double x = 8 + 16 * (fromCentre.x * right.getX() + fromCentre.y * right.getY() + fromCentre.z * right.getZ());
		double y = 8 - 16 * (fromCentre.x * up.getX() + fromCentre.y * up.getY() + fromCentre.z * up.getZ());

		Kind kind = kindOf(state);
		int closest = 0;
		double closestDistance = Double.MAX_VALUE;
		for (int slot = 0; slot < 3; slot++) {
			double dx = x - kind.slotX(slot);
			double dy = y - kind.slotY(slot);
			double distance = dx * dx + dy * dy;
			if (distance < closestDistance) {
				closest = slot;
				closestDistance = distance;
			}
		}
		return closest;
	}

	// ---- Same extras as the vanilla furnace ----------------------------------------------------

	@Override
	protected boolean hasAnalogOutputSignal(final BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(final BlockState state, final Level level, final BlockPos pos, final Direction direction) {
		return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
	}

	@Override
	protected void affectNeighborsAfterRemoval(final BlockState state, final ServerLevel level, final BlockPos pos, final boolean movedByPiston) {
		Containers.updateNeighboursAfterDestroy(state, level, pos);
	}

	/** Sounds and smoke while it's burning, like the vanilla block of each kind, whichever way it faces. */
	@Override
	public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}
		Vec3 centre = Vec3.atCenterOf(pos);
		if (random.nextDouble() < 0.1) {
			SoundEvent sound = switch (this.kind) {
				case FURNACE -> SoundEvents.FURNACE_FIRE_CRACKLE;
				case BLAST_FURNACE -> SoundEvents.BLASTFURNACE_FIRE_CRACKLE;
				case SMOKER -> SoundEvents.SMOKER_SMOKE;
			};
			level.playLocalSound(centre.x, centre.y, centre.z, sound, SoundSource.BLOCKS, 1.0F, 1.0F, false);
		}
		FrontAndTop orientation = state.getValue(ORIENTATION);
		Vec3 up = Vec3.atLowerCornerOf(orientation.top().getUnitVec3i());
		if (this.kind == Kind.SMOKER) {
			// Smoke drifts out of the top of a smoker, not the front.
			Vec3 p = centre.add(up.scale(0.6));
			level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0.0, 0.0, 0.0);
			return;
		}
		Vec3 out = Vec3.atLowerCornerOf(orientation.front().getUnitVec3i()).scale(0.52);
		Vec3 across = Vec3.atLowerCornerOf(rightOf(orientation).getUnitVec3i()).scale(random.nextDouble() * 0.6 - 0.3);
		// Out of the bottom part of the front: the fire opening (6 pixels) or the vent (9 pixels).
		double height = this.kind == Kind.FURNACE ? 6.0 : 9.0;
		Vec3 p = centre.add(out).add(across).add(up.scale(-0.5 + random.nextDouble() * height / 16.0));
		level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0.0, 0.0, 0.0);
		if (this.kind == Kind.FURNACE) {
			level.addParticle(ParticleTypes.FLAME, p.x, p.y, p.z, 0.0, 0.0, 0.0);
		}
	}
}
