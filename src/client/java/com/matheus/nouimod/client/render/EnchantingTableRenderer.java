package com.matheus.nouimod.client.render;

import com.matheus.nouimod.client.enchanting.EnchantingReadout;
import com.matheus.nouimod.enchanting.EnchantingData;
import com.matheus.nouimod.enchanting.EnchantingTableAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.client.renderer.blockentity.state.EnchantTableRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Enchanting tables: vanilla's floating book, plus
 * <ul>
 * <li>the item lying open on the book, turning and bobbing with it;</li>
 * <li>the lapis on the red cloth of whichever side faces you;</li>
 * <li>a readout above with the 3 offers, like the vanilla screen: the hinted
 * enchantment, the
 * level needed, the XP levels it takes and the lapis (in blue; red what you
 * can't afford).
 * Aim at one and right-click to enchant.</li>
 * </ul>
 */
public class EnchantingTableRenderer
		implements BlockEntityRenderer<EnchantingTableBlockEntity, EnchantingTableRenderer.State> {
	private static final float PX = 1.0F / 16.0F;
	/** The item on the book. */
	private static final float ITEM_SIZE = 0.3F;
	/** Height above the table top (the book floats at 0.1). */
	private static final float ITEM_LIFT = 0.5F;
	/** How far back it leans, matching the open pages. */
	private static final float ITEM_TILT = 10.0F;
	/**
	 * The lapis, on the side's red cloth (which hangs down from the top, 8 pixels
	 * wide at the top).
	 */
	private static final float LAPIS_SIZE = 4.0F * PX;
	private static final float LAPIS_HEIGHT = 10.25F * PX;
	private static final float TEXT_SCALE = 0.016F;
	private static final int LINE_HEIGHT = 10;
	private static final float READOUT_BOTTOM = 1.45F;
	private static final double READOUT_RANGE = 6.0;

	private static final int AFFORDABLE = 0x80FF20;
	private static final int UNAFFORDABLE = 0xFF6060;
	private static final int LAPIS = 0x5577FF;
	private static final int PLAIN = 0xFFFFFF;
	private static final int CURSE = 0xFF5555;
	private static final int HOVERED = 0xFFFF55;
	private static final int QUIET = 0xAAAAAA;

	public static class State extends EnchantTableRenderState {
		public final ItemStackRenderState item = new ItemStackRenderState();
		public final ItemStackRenderState lapis = new ItemStackRenderState();
		public int lapisCount;
		public Direction lapisSide = Direction.NORTH;
		public final List<Component> lines = new ArrayList<>();
	}

	private final EnchantTableRenderer vanilla;
	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public EnchantingTableRenderer(final BlockEntityRendererProvider.Context context) {
		this.vanilla = new EnchantTableRenderer(context);
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
			final EnchantingTableBlockEntity table, final State state, final float partialTicks,
			final Vec3 cameraPosition,
			final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		this.vanilla.extractRenderState(table, state, partialTicks, cameraPosition, breakProgress);
		EnchantingData data = ((EnchantingTableAccess) table).nouimod$data();
		Level level = table.getLevel();
		LocalPlayer player = Minecraft.getInstance().player;
		BlockPos pos = table.getBlockPos();
		int seed = (int) pos.asLong();
		this.itemModelResolver.updateForTopItem(state.item, data.item, ItemDisplayContext.FIXED, level, null, seed);
		this.itemModelResolver.updateForTopItem(state.lapis, data.lapis, ItemDisplayContext.FIXED, level, null,
				seed + 1);
		state.lapisCount = data.lapis.getCount();
		state.lines.clear();
		if (player == null || level == null) {
			EnchantingReadout.clearHovered(pos);
			return;
		}
		Vec3 eye = player.getEyePosition(partialTicks);
		Vec3 centre = Vec3.atCenterOf(pos);
		state.lapisSide = Direction.getApproximateNearest(eye.x - centre.x, 0.0, eye.z - centre.z);

		// The offers.
		List<Integer> options = new ArrayList<>();
		for (int i = 0; i < EnchantingData.OPTIONS; i++) {
			if (data.offers[i].cost() > 0) {
				options.add(i);
			}
		}
		if (data.item.isEmpty() || options.isEmpty() || player.distanceToSqr(centre) > READOUT_RANGE * READOUT_RANGE) {
			EnchantingReadout.clearHovered(pos);
			return;
		}
		int hovered = this.aimedLine(pos, options.size(), player, partialTicks, options, data, level);
		for (int line = 0; line < options.size(); line++) {
			state.lines.add(this.offerLine(options.get(line), data, player, level, line == hovered));
		}
		if (hovered >= 0) {
			EnchantingReadout.setHovered(pos, options.get(hovered));
		} else {
			EnchantingReadout.clearHovered(pos);
		}
	}

	/**
	 * "Sharpness III . . . ? Lvl 30 · 3 XP · 3 Lapis", red for what you can't
	 * afford.
	 */
	private Component offerLine(final int option, final EnchantingData data, final LocalPlayer player,
			final Level level, final boolean hovered) {
		EnchantingData.Offer offer = data.offers[option];
		int spent = option + 1; // vanilla: the 1st offer takes 1 level and 1 lapis, the 2nd 2, the 3rd 3
		boolean creative = player.hasInfiniteMaterials();
		MutableComponent line = Component.empty().append(this.clue(offer, level, hovered));
		line.append(Component.literal("   "));
		line.append(Component.translatable("readout.nouimod.enchant_level", offer.cost())
				.withColor(creative || player.experienceLevel >= offer.cost() ? AFFORDABLE : UNAFFORDABLE));
		line.append(Component.literal(" · ").withColor(QUIET));
		line.append(Component.translatable("readout.nouimod.enchant_xp", spent)
				.withColor(creative || player.experienceLevel >= spent ? AFFORDABLE : UNAFFORDABLE));
		line.append(Component.literal(" · ").withColor(QUIET));
		line.append(Component.translatable("readout.nouimod.enchant_lapis", spent)
				.withColor(creative || data.lapis.getCount() >= spent ? LAPIS : UNAFFORDABLE));
		return line;
	}

	/**
	 * The one enchantment the vanilla screen hints at, as "Sharpness III . . . ?".
	 */
	private Component clue(final EnchantingData.Offer offer, final Level level, final boolean hovered) {
		Holder<Enchantment> enchantment = offer.clue()
				.flatMap(key -> level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key))
				.map(reference -> (Holder<Enchantment>) reference)
				.orElse(null);
		if (enchantment == null) {
			return Component.literal("? ? ?").withColor(hovered ? HOVERED : QUIET);
		}
		int color = hovered ? HOVERED : enchantment.is(EnchantmentTags.CURSE) ? CURSE : PLAIN;
		Component name = Enchantment.getFullname(enchantment, offer.clueLevel()).copy().withColor(color);
		return Component.translatable("container.enchant.clue", name).withColor(color);
	}

	/**
	 * Which line of the readout the player is aiming at, or -1. The readout faces
	 * the camera,
	 * so this checks where the line of sight crosses the plane it's drawn in.
	 */
	private int aimedLine(
			final BlockPos pos, final int count, final LocalPlayer player, final float partialTicks,
			final List<Integer> options,
			final EnchantingData data, final Level level) {
		Vec3 eye = player.getEyePosition(partialTicks);
		Vec3 look = player.getViewVector(partialTicks);
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			return -1; // looking straight up or down
		}
		right = right.normalize();
		Vec3 up = right.cross(look).normalize();
		Vec3 bottom = Vec3.atLowerCornerOf(pos).add(0.5, READOUT_BOTTOM, 0.5);
		double distance = bottom.subtract(eye).dot(look);
		if (distance <= 0.0 || distance > player.blockInteractionRange() + 1.5) {
			return -1;
		}
		Vec3 offset = eye.add(look.scale(distance)).subtract(bottom);
		double across = offset.dot(right);
		double height = offset.dot(up) / TEXT_SCALE; // in text pixels above the bottom edge
		for (int line = 0; line < count; line++) {
			double middle = (count - line) * LINE_HEIGHT - 4.5;
			double halfWidth = (this.font.width(this.offerLine(options.get(line), data, player, level, false)) / 2.0
					+ 2.0) * TEXT_SCALE;
			if (Math.abs(height - middle) <= LINE_HEIGHT / 2.0 && Math.abs(across) <= halfWidth) {
				return line;
			}
		}
		return -1;
	}

	// ---- Submit
	// ----------------------------------------------------------------------------------

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector,
			final CameraRenderState camera) {
		this.vanilla.submit(state, poseStack, collector, camera);
		if (!state.item.isEmpty()) {
			this.submitItemOnBook(state, poseStack, collector);
		}
		if (!state.lapis.isEmpty()) {
			this.submitLapis(state, poseStack, collector);
		}
		this.submitReadout(state, poseStack, collector, camera);
	}

	/**
	 * The same moves vanilla makes for the book (float, bob, turn to the nearest
	 * player), then the item faces out of it.
	 */
	private void submitItemOnBook(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.75F, 0.5F);
		// Vanilla floats the book 0.1 above the table; the item sits higher, so it
		// shows above the pages.
		poseStack.translate(0.0F, ITEM_LIFT + (float) Math.sin(state.time * 0.1F) * 0.01F, 0.0F);
		poseStack.rotate(Axis.YP, -state.yRot); // now -x points the way the book faces (toward the player)
		poseStack.translate(-0.04F, 0.0F, 0.0F); // just in front of the spine
		poseStack.rotateDegrees(Axis.ZP, -ITEM_TILT); // lean back, top away from the player
		poseStack.rotateDegrees(Axis.YP, -90.0F); // the item faces -x, front side out, like in the hotbar
		poseStack.scale(ITEM_SIZE, ITEM_SIZE, ITEM_SIZE);
		state.item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** Flat on the red cloth of the side facing the viewer, with its count. */
	private void submitLapis(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		Direction side = state.lapisSide;
		poseStack.pushPose();
		poseStack.translate(0.5F + side.getStepX() * (0.5F + PX / 32.0F), LAPIS_HEIGHT,
				0.5F + side.getStepZ() * (0.5F + PX / 32.0F));
		poseStack.rotateDegrees(Axis.YP, -side.toYRot()); // +z (the item's front) now points out of that side
		poseStack.translate(0.0F, 0.0F, ItemCountText.frontDepth(state.lapis, LAPIS_SIZE));
		poseStack.pushPose();
		poseStack.scale(LAPIS_SIZE, LAPIS_SIZE, LAPIS_SIZE);
		FacingItems.faceFront(poseStack);
		state.lapis.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
		if (state.lapisCount > 1) {
			ItemCountText.submit(poseStack, collector, this.font, state.lapis, state.lapisCount, LAPIS_SIZE,
					state.lightCoords);
		}
		poseStack.popPose();
	}

	/** The offers, facing the camera like a name tag, the first on top. */
	private void submitReadout(final State state, final PoseStack poseStack, final SubmitNodeCollector collector,
			final CameraRenderState camera) {
		int count = state.lines.size();
		if (count == 0) {
			return;
		}
		poseStack.pushPose();
		poseStack.translate(0.5F, READOUT_BOTTOM, 0.5F);
		poseStack.rotate(camera.orientation);
		poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE); // text is drawn with y going down
		for (int i = 0; i < count; i++) {
			Component line = state.lines.get(i);
			float y = -(count - i) * LINE_HEIGHT;
			collector.submitText(
					poseStack, -this.font.width(line) / 2.0F, y, line.getVisualOrderText(), false,
					Font.DisplayMode.NORMAL,
					LightCoordsUtil.FULL_BRIGHT, PLAIN | 0xFF000000, 0x40000000, 0);
		}
		poseStack.popPose();
	}
}
