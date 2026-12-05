package com.matheus.nouimod.client.render;

import com.matheus.nouimod.beacon.BeaconInteractions;
import com.matheus.nouimod.beacon.NoUiBeacon;
import com.matheus.nouimod.client.beacon.BeaconReadout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BeaconRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Beacons: vanilla's beam, plus, while a payment lies on the beacon,
 * <ul>
 *   <li>the payment, flat on the side facing you;</li>
 *   <li>a readout floating above, split by the beam: the primary powers on the left, the
 *       secondary ones (the picked primary at level II, and regeneration) on the right. Green:
 *       you can pick it; red: the pyramid isn't big enough; blue: the beacon's doing it now.
 *       "»" marks what's picked. Aim at one (it's underlined) and right-click to pick it.</li>
 * </ul>
 */
public class BeaconPowersRenderer implements BlockEntityRenderer<BeaconBlockEntity, BeaconPowersRenderer.State> {
	private static final float TEXT_SCALE = 0.016F;
	private static final int LINE_HEIGHT = 10;
	/** Height of the readout's top line above the beacon's bottom. */
	private static final float READOUT_TOP = 2.3F;
	/** Gap between the beam and each column, in text pixels (the beam's glow is about this wide). */
	private static final float GAP = 18.0F;
	private static final double READOUT_RANGE = 8.0;

	private static final int USABLE = 0x55FF55;
	private static final int UNUSABLE = 0xFF5555;
	private static final int ACTIVE = 0x55AAFF;

	/** One line of the readout. */
	public record Line(Component text, int width, boolean secondary, Holder<MobEffect> effect) {
	}

	public static class State extends BeaconRenderState {
		public final ItemStackRenderState payment = new ItemStackRenderState();
		public Direction paymentSide = Direction.NORTH;
		public final List<Line> left = new ArrayList<>();
		public final List<Line> right = new ArrayList<>();
	}

	private final BeaconRenderer<BeaconBlockEntity> vanilla = new BeaconRenderer<>();
	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public BeaconPowersRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return this.vanilla.shouldRenderOffScreen();
	}

	@Override
	public int getViewDistance() {
		return this.vanilla.getViewDistance();
	}

	@Override
	public boolean shouldRender(final BeaconBlockEntity beacon, final Vec3 cameraPosition) {
		return this.vanilla.shouldRender(beacon, cameraPosition);
	}

	@Override
	public void extractRenderState(
		final BeaconBlockEntity beacon, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		this.vanilla.extractRenderState(beacon, state, partialTicks, cameraPosition, breakProgress);
		NoUiBeacon data = (NoUiBeacon) beacon;
		Level level = beacon.getLevel();
		LocalPlayer player = Minecraft.getInstance().player;
		BlockPos pos = beacon.getBlockPos();
		state.left.clear();
		state.right.clear();
		this.itemModelResolver.updateForTopItem(state.payment, data.nouimod$payment(), ItemDisplayContext.FIXED, level, null, (int) pos.asLong());
		if (data.nouimod$payment().isEmpty() || player == null || level == null) {
			BeaconReadout.clear(pos);
			return;
		}
		Vec3 eye = player.getEyePosition(partialTicks);
		state.paymentSide = BeaconInteractions.paymentSide(pos, eye);
		if (player.distanceToSqr(Vec3.atCenterOf(pos)) > READOUT_RANGE * READOUT_RANGE) {
			BeaconReadout.clear(pos);
			return;
		}

		Holder<MobEffect> pendingPrimary = data.nouimod$pendingPrimary();
		BeaconReadout.Aim aim = this.aimed(pos, player, partialTicks, data);
		int levels = data.nouimod$levels();
		for (Holder<MobEffect> effect : BeaconInteractions.primaryOptions()) {
			boolean usable = BeaconInteractions.requiredLevels(effect) <= levels;
			boolean active = effect.equals(data.nouimod$primary());
			state.left.add(this.line(effect.value().getDisplayName(), false, effect, usable, active, effect.equals(pendingPrimary), aim));
		}
		for (Holder<MobEffect> effect : BeaconInteractions.secondaryOptions(pendingPrimary)) {
			boolean levelTwo = effect.equals(pendingPrimary);
			Component name = levelTwo
				? Component.translatable("potion.withAmplifier", effect.value().getDisplayName(), Component.translatable("potion.potency.1"))
				: effect.value().getDisplayName();
			boolean usable = levels >= BeaconInteractions.SECONDARY_LEVELS;
			boolean active = effect.equals(data.nouimod$secondary()) && (!levelTwo || effect.equals(data.nouimod$primary()));
			state.right.add(this.line(name, true, effect, usable, active, effect.equals(data.nouimod$pendingSecondary()), aim));
		}
		if (aim != null) {
			BeaconReadout.set(aim);
		} else {
			BeaconReadout.clear(pos);
		}
	}

	private Line line(
		final Component name, final boolean secondary, final Holder<MobEffect> effect, final boolean usable, final boolean active,
		final boolean picked, final BeaconReadout.@Nullable Aim aim
	) {
		int color = active ? ACTIVE : usable ? USABLE : UNUSABLE;
		boolean hovered = aim != null && aim.secondary() == secondary && aim.effect().equals(effect);
		MutableComponent text = Component.literal(picked ? "» " : "").append(name).withColor(color);
		if (hovered) {
			text = text.withStyle(style -> style.withUnderlined(true));
		}
		return new Line(text, this.font.width(text), secondary, effect);
	}

	/**
	 * Which power the player is aiming at, or null. The readout faces the camera, so this checks
	 * where the line of sight crosses the plane it's drawn in. Measured with the "»" mark, so the
	 * area doesn't jump when something gets picked.
	 */
	private BeaconReadout.@Nullable Aim aimed(final BlockPos pos, final LocalPlayer player, final float partialTicks, final NoUiBeacon data) {
		Vec3 eye = player.getEyePosition(partialTicks);
		Vec3 look = player.getViewVector(partialTicks);
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			return null;
		}
		right = right.normalize();
		Vec3 up = right.cross(look).normalize();
		Vec3 top = Vec3.atLowerCornerOf(pos).add(0.5, READOUT_TOP, 0.5);
		double distance = top.subtract(eye).dot(look);
		if (distance <= 0.0 || distance > player.blockInteractionRange() + 3.0) {
			return null;
		}
		Vec3 offset = eye.add(look.scale(distance)).subtract(top);
		double across = offset.dot(right) / TEXT_SCALE; // text pixels right of the beam
		double down = -offset.dot(up) / TEXT_SCALE;     // text pixels below the top line's top
		int row = (int) Math.floor(down / LINE_HEIGHT);
		if (down < 0.0 || row < 0) {
			return null;
		}
		List<Holder<MobEffect>> column;
		boolean secondary;
		if (across < -GAP + 2.0) {
			column = BeaconInteractions.primaryOptions();
			secondary = false;
		} else if (across > GAP - 2.0) {
			column = BeaconInteractions.secondaryOptions(data.nouimod$pendingPrimary());
			secondary = true;
		} else {
			return null;
		}
		if (row >= column.size()) {
			return null;
		}
		Holder<MobEffect> effect = column.get(row);
		Component widest = Component.literal("» ").append(secondary && effect.equals(data.nouimod$pendingPrimary())
			? Component.translatable("potion.withAmplifier", effect.value().getDisplayName(), Component.translatable("potion.potency.1"))
			: effect.value().getDisplayName());
		double width = this.font.width(widest) + 2.0;
		boolean within = secondary ? across <= GAP + width : across >= -GAP - width;
		return within ? new BeaconReadout.Aim(pos.immutable(), secondary, effect) : null;
	}

	// ---- Submit ----------------------------------------------------------------------------------

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		this.vanilla.submit(state, poseStack, collector, camera);
		if (!state.payment.isEmpty()) {
			this.submitPayment(state, poseStack, collector);
		}
		if (!state.left.isEmpty() || !state.right.isEmpty()) {
			this.submitReadout(state, poseStack, collector, camera);
		}
	}

	/** Flat on the side facing the viewer, in the middle. */
	private void submitPayment(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		Direction side = state.paymentSide;
		float out = 0.5F + 1.0F / 512.0F;
		poseStack.pushPose();
		poseStack.translate(0.5F + side.getStepX() * out, 0.5F, 0.5F + side.getStepZ() * out);
		poseStack.rotateDegrees(Axis.YP, -side.toYRot()); // +z (the item's front) points out of that side
		float size = BeaconInteractions.PAYMENT_SIZE;
		poseStack.translate(0.0F, 0.0F, ItemCountText.frontDepth(state.payment, size));
		poseStack.scale(size, size, size);
		// Its own light: the beacon glows, and its block is see-through.
		FacingItems.faceFront(poseStack);
		state.payment.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** The two columns, either side of the beam, facing the camera like name tags. */
	private void submitReadout(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0.5F, READOUT_TOP, 0.5F);
		poseStack.rotate(camera.orientation);
		poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE); // text is drawn with y going down
		for (int i = 0; i < state.left.size(); i++) {
			Line line = state.left.get(i);
			this.drawLine(poseStack, collector, line, -GAP - line.width(), i * LINE_HEIGHT);
		}
		for (int i = 0; i < state.right.size(); i++) {
			this.drawLine(poseStack, collector, state.right.get(i), GAP, i * LINE_HEIGHT);
		}
		poseStack.popPose();
	}

	private void drawLine(final PoseStack poseStack, final SubmitNodeCollector collector, final Line line, final float x, final float y) {
		collector.submitText(
			poseStack, x, y, line.text().getVisualOrderText(), false, Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0x40000000, 0
		);
	}
}
