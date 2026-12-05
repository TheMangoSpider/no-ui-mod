package com.matheus.nouimod.client.render;

import com.matheus.nouimod.anvil.AnvilBlockEntity;
import com.matheus.nouimod.anvil.AnvilLayout;
import com.matheus.nouimod.client.anvil.AnvilReadout;
import com.matheus.nouimod.client.anvil.AnvilRenameScreen;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws an anvil's 2 items lying on top, and above it a readout facing you, like a name tag,
 * with only the lines that matter:
 * <pre>
 *   ✎ Diamond Sword            the name it'll get (right-click it to type a new one)
 *   + Sharpness V              enchantments it gains or that go up
 *   ✗ Smite (won't apply)      enchantments from the right item that get dropped
 *   Durability +400 (…/…)      for repairs
 *   Uses 2 Diamond             how many materials a repair uses
 *   Enchantment Cost: 12       green if you can afford it, red if not, or "Too Expensive!"
 * </pre>
 */
public class AnvilRenderer implements BlockEntityRenderer<AnvilBlockEntity, AnvilRenderer.State> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	private static final float ITEM_SCALE = AnvilLayout.SLOT_PIXELS * PX;
	/** Readout text: one font pixel in blocks (a name tag uses 0.025). */
	private static final float TEXT_SCALE = 0.016F;
	private static final int LINE_HEIGHT = 10;
	/** The readout's bottom edge, above the anvil's bottom, in blocks. */
	private static final float READOUT_BOTTOM = 1.3F;
	/** Only show the readout to players this close (blocks). */
	private static final double READOUT_RANGE = 6.0;
	private static final int HIGHLIGHT_COLOR = 0x50FFFFFF;

	/** Vanilla's anvil screen colours: green cost, red cost, enchantment names... */
	private static final int AFFORDABLE = 0x80FF20;
	private static final int UNAFFORDABLE = 0xFF6060;
	private static final int GAINED = 0x55FFFF;
	private static final int DROPPED = 0xAA7777;
	private static final int PLAIN = 0xFFFFFF;
	private static final int QUIET = 0xAAAAAA;
	private static final int HOVERED_NAME = 0xFFFF55;

	public static class State extends BlockEntityRenderState {
		public Direction along = Direction.EAST;
		public Direction toward = Direction.SOUTH;
		public final ItemStackRenderState[] items = {new ItemStackRenderState(), new ItemStackRenderState()};
		public final int[] counts = new int[2];
		public int hoveredSlot = -1;
		/** The readout's lines, top first; empty if it isn't shown. */
		public final List<Line> lines = new ArrayList<>();
	}

	/** One readout line, with its width in font pixels. */
	public record Line(Component text, int color, int width) {
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public AnvilRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	// ---- Extract ---------------------------------------------------------------------------------

	@Override
	public void extractRenderState(
		final AnvilBlockEntity anvil, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(anvil, state, partialTicks, cameraPosition, breakProgress);
		Level level = anvil.getLevel();
		BlockPos pos = anvil.getBlockPos();
		state.along = AnvilLayout.along(anvil.getBlockState());
		state.toward = AnvilLayout.toward(anvil.getBlockState());
		if (level != null) {
			state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.above());
		}
		int seed = (int) pos.asLong();
		for (int slot = 0; slot < 2; slot++) {
			ItemStack stack = anvil.getItem(slot);
			this.itemModelResolver.updateForTopItem(state.items[slot], stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = stack.getCount();
		}
		HitResult hit = Minecraft.getInstance().hitResult;
		state.hoveredSlot = hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)
			? AnvilLayout.slotAt(anvil.getBlockState(), pos, blockHit)
			: -1;

		state.lines.clear();
		LocalPlayer player = Minecraft.getInstance().player;
		boolean hasItems = !anvil.getItem(0).isEmpty() || !anvil.getItem(1).isEmpty();
		if (player == null || !hasItems || player.distanceToSqr(Vec3.atCenterOf(pos)) > READOUT_RANGE * READOUT_RANGE) {
			AnvilReadout.clearHoveredName(pos);
			return;
		}
		AnvilRenameScreen editing = AnvilReadout.editing != null && AnvilReadout.editing.pos().equals(pos) ? AnvilReadout.editing : null;
		boolean nameHovered = !anvil.getItem(0).isEmpty() && editing == null && this.isAimingAtNameLine(anvil, player, partialTicks);
		this.buildLines(anvil, player, editing, nameHovered, level, state.lines);
		if (nameHovered) {
			AnvilReadout.setHoveredName(pos, anvil.getItemName());
		} else {
			AnvilReadout.clearHoveredName(pos);
		}
	}

	private void buildLines(
		final AnvilBlockEntity anvil, final LocalPlayer player, final @Nullable AnvilRenameScreen editing, final boolean nameHovered,
		final @Nullable Level level, final List<Line> lines
	) {
		ItemStack left = anvil.getItem(0);
		ItemStack right = anvil.getItem(1);
		ItemStack result = anvil.getResult();

		// The name, like the screen's name box: what's being typed (with a blinking cursor), or the name it'll get.
		if (!left.isEmpty()) {
			MutableComponent name;
			if (editing != null) {
				String typed = editing.value();
				int cursor = Math.min(editing.cursor(), typed.length());
				boolean blinkOn = level == null || level.getGameTime() / 6 % 2 == 0;
				name = Component.literal("✎ " + typed.substring(0, cursor) + (blinkOn ? "|" : " ") + typed.substring(cursor));
			} else {
				name = Component.literal("✎ " + anvil.getItemName());
				if (nameHovered) {
					name.withStyle(ChatFormatting.UNDERLINE);
				}
			}
			this.add(lines, name, editing != null || nameHovered ? HOVERED_NAME : PLAIN);
		}

		if (!result.isEmpty()) {
			// Enchantments it gains, or that go up a level.
			ItemEnchantments before = EnchantmentHelper.getEnchantmentsForCrafting(left);
			ItemEnchantments after = EnchantmentHelper.getEnchantmentsForCrafting(result);
			for (Object2IntMap.Entry<Holder<Enchantment>> entry : after.entrySet()) {
				if (entry.getIntValue() > before.getLevel(entry.getKey())) {
					this.add(lines, Component.literal("+ ").append(Enchantment.getFullname(entry.getKey(), entry.getIntValue())), GAINED);
				}
			}
			// Enchantments the right item brings that don't make it (they conflict or don't fit).
			ItemEnchantments offered = EnchantmentHelper.getEnchantmentsForCrafting(right);
			for (Object2IntMap.Entry<Holder<Enchantment>> entry : offered.entrySet()) {
				if (after.getLevel(entry.getKey()) == 0) {
					Component enchantment = Enchantment.getFullname(entry.getKey(), entry.getIntValue()).copy().withStyle(ChatFormatting.STRIKETHROUGH);
					this.add(lines, Component.literal("✗ ").append(Component.translatable("readout.nouimod.anvil_dropped", enchantment)), DROPPED);
				}
			}
			// Repairs: how much durability it gets back, and how many materials that takes.
			if (left.isDamageableItem() && result.getDamageValue() < left.getDamageValue()) {
				int max = result.getMaxDamage();
				this.add(lines, Component.translatable(
					"readout.nouimod.anvil_durability", left.getDamageValue() - result.getDamageValue(), max - result.getDamageValue(), max
				), PLAIN);
			}
			if (anvil.getMaterialCost() > 0) {
				this.add(lines, Component.translatable("readout.nouimod.anvil_uses", anvil.getMaterialCost(), right.getHoverName()), QUIET);
			}
		}

		// The cost, like the screen: green if they can afford it, red if not, or "Too Expensive!".
		int cost = anvil.getCost();
		boolean creative = player.hasInfiniteMaterials();
		if (cost >= AnvilBlockEntity.TOO_EXPENSIVE && !creative) {
			this.add(lines, Component.translatable("container.repair.expensive"), UNAFFORDABLE);
		} else if (cost > 0 && !result.isEmpty()) {
			boolean affordable = creative || player.experienceLevel >= cost;
			this.add(lines, Component.translatable("container.repair.cost", cost), affordable ? AFFORDABLE : UNAFFORDABLE);
		}
	}

	private void add(final List<Line> lines, final Component text, final int color) {
		lines.add(new Line(text, 0xFF000000 | color, this.font.width(text)));
	}

	/**
	 * Whether the player is looking at the readout's top line, the name. The readout faces the
	 * camera like a name tag, so in first person its "up" and "right" match the view's.
	 */
	private boolean isAimingAtNameLine(final AnvilBlockEntity anvil, final LocalPlayer player, final float partialTicks) {
		int lineCount = this.countLines(anvil, player);
		if (lineCount == 0) {
			return false;
		}
		Vec3 eye = player.getEyePosition(partialTicks);
		Vec3 look = player.getViewVector(partialTicks);
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			return false; // looking straight up or down
		}
		right = right.normalize();
		Vec3 up = right.cross(look).normalize();
		// The name line's middle: the top line, centred above the anvil.
		double upFromBottom = ((lineCount - 1) * LINE_HEIGHT + 4.5) * TEXT_SCALE;
		Vec3 bottom = Vec3.atLowerCornerOf(anvil.getBlockPos()).add(0.5, READOUT_BOTTOM, 0.5);
		Vec3 middle = bottom.add(up.scale(upFromBottom));
		double distance = middle.subtract(eye).dot(look);
		if (distance <= 0.0) {
			return false;
		}
		Vec3 offset = eye.add(look.scale(distance)).subtract(middle);
		String name = "✎ " + anvil.getItemName();
		double halfWidth = (this.font.width(name) / 2.0 + 2.0) * TEXT_SCALE;
		double halfHeight = (LINE_HEIGHT / 2.0) * TEXT_SCALE;
		return Math.abs(offset.dot(right)) <= halfWidth && Math.abs(offset.dot(up)) <= halfHeight;
	}

	/** How many lines the readout will have (built once without highlighting, just to count). */
	private int countLines(final AnvilBlockEntity anvil, final LocalPlayer player) {
		List<Line> lines = new ArrayList<>();
		this.buildLines(anvil, player, null, false, anvil.getLevel(), lines);
		return lines.size();
	}

	// ---- Submit ----------------------------------------------------------------------------------

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		Direction away = state.toward.getOpposite();
		for (int slot = 0; slot < 2; slot++) {
			float along = AnvilLayout.SLOT_ALONG_PIXELS[slot] * PX;
			float cx = 0.5F + along * state.along.getStepX();
			float cz = 0.5F + along * state.along.getStepZ();
			if (slot == state.hoveredSlot) {
				submitHighlight(poseStack, collector, cx, cz);
			}
			ItemStackRenderState item = state.items[slot];
			if (item.isEmpty()) {
				continue;
			}
			poseStack.pushPose();
			poseStack.translate(cx, 1.0F + PX / 4.0F, cz);
			poseStack.rotateDegrees(Axis.YP, 180.0F - away.toYRot()); // top of the sprite points away from the player
			poseStack.rotateDegrees(Axis.XP, -90.0F);                  // lay it flat, face up
			poseStack.pushPose();
			poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
			FacingItems.faceFront(poseStack);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
			if (state.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[slot], ITEM_SCALE, state.lightCoords);
			}
			poseStack.popPose();
		}
		this.submitReadout(state, poseStack, collector, camera);
	}

	/** The readout, facing the camera like a name tag. */
	private void submitReadout(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		int count = state.lines.size();
		if (count == 0) {
			return;
		}
		poseStack.pushPose();
		poseStack.translate(0.5F, READOUT_BOTTOM, 0.5F);
		poseStack.rotate(camera.orientation);
		poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE); // text is drawn with y going down
		for (int i = 0; i < count; i++) {
			Line line = state.lines.get(i);
			float y = -(count - i) * LINE_HEIGHT; // top line first; the last line sits on the bottom edge
			collector.submitText(
				poseStack, -line.width() / 2.0F, y, line.text().getVisualOrderText(), false, Font.DisplayMode.NORMAL,
				LightCoordsUtil.FULL_BRIGHT, line.color(), 0x40000000, 0
			);
		}
		poseStack.popPose();
	}

	/** A see-through white square over the slot the player is looking at. */
	private static void submitHighlight(final PoseStack poseStack, final SubmitNodeCollector collector, final float cx, final float cz) {
		float half = (AnvilLayout.SLOT_PIXELS / 2.0F + 0.25F) * PX;
		float y = 1.0F + PX / 8.0F; // just above the surface so it doesn't flicker into it
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			buffer.addVertex(pose, cx - half, y, cz - half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx - half, y, cz + half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx + half, y, cz + half).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, cx + half, y, cz - half).setColor(HIGHLIGHT_COLOR);
		});
	}
}
