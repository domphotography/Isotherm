package dev.hotcoldwhat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hotcoldwhat.HotColdWhat;
import dev.hotcoldwhat.net.Payloads;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Lays a coat of light over blocks that are hot enough to glow. It is as bright at night as by day. */
public final class GlowRenderer {
	private static final Identifier TEXTURE = HotColdWhat.id("textures/misc/glow.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	/** Slightly outside the block, or the two surfaces would flicker. */
	private static final float LIFT = 0.003F;
	/** Floats per face: four corners and the colour. */
	private static final int STRIDE = 4 * 5 + 1;
	private static final int REBUILD_TICKS = 10;
	private static final Long2ObjectOpenHashMap<Section> SECTIONS = new Long2ObjectOpenHashMap<>();
	private static @Nullable ClientLevel level;

	private static final class Section {
		final Payloads.Glow glow;
		float[] faces = {};
		/** Game time, or -1 before the first time. */
		long builtAt = -1;

		Section(Payloads.Glow glow) {
			this.glow = glow;
		}
	}

	private GlowRenderer() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Glow.TYPE, (glow, context) -> {
			forgetOldLevel(context.client().level);
			if (glow.blocks().length == 0) {
				SECTIONS.remove(glow.section());
			} else {
				SECTIONS.put(glow.section(), new Section(glow));
			}
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(GlowRenderer::submit);
	}

	static void reset() {
		SECTIONS.clear();
	}

	private static void forgetOldLevel(@Nullable ClientLevel now) {
		if (level != now) {
			SECTIONS.clear();
			level = now;
		}
	}

	/** Brightness of a block from 1 to 63, or 0 if it does not glow. */
	public static int brightness(BlockPos pos) {
		Section s = SECTIONS.get(SectionPos.asLong(pos));
		if (s != null) {
			int index = (pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15;
			for (int i = 0; i < s.glow.blocks().length; i++) {
				if (s.glow.blocks()[i] == index) {
					return s.glow.brightness()[i];
				}
			}
		}

		return 0;
	}

	/** How many faces were drawn in the last frame, for tests. */
	public static int facesDrawn() {
		return SECTIONS.values().stream().mapToInt(s -> s.faces.length / STRIDE).sum();
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel now = Minecraft.getInstance().level;
		forgetOldLevel(now);
		if (now == null || SECTIONS.isEmpty()) {
			return;
		}

		Vec3 camera = context.levelState().cameraRenderState.pos;
		RenderType type = RenderTypes.entityTranslucentEmissive(TEXTURE);
		PoseStack pose = context.poseStack();
		for (Long2ObjectMap.Entry<Section> e : SECTIONS.long2ObjectEntrySet()) {
			Section s = e.getValue();
			SectionPos at = SectionPos.of(e.getLongKey());
			// Neighbouring blocks may have come or gone, so the visible faces are looked up again now and then.
			if (s.builtAt < 0 || Math.abs(now.getGameTime() - s.builtAt) >= REBUILD_TICKS) {
				s.faces = build(now, at, s.glow);
				s.builtAt = now.getGameTime();
			}

			float[] faces = s.faces;
			if (faces.length > 0) {
				pose.pushPose();
				pose.translate(at.minBlockX() - camera.x, at.minBlockY() - camera.y, at.minBlockZ() - camera.z);
				context.submitNodeCollector().submitCustomGeometry(pose, type, (p, buffer) -> draw(p, buffer, faces));
				pose.popPose();
			}
		}
	}

	private static float[] build(ClientLevel level, SectionPos at, Payloads.Glow glow) {
		FloatArrayList out = new FloatArrayList();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (int i = 0; i < glow.blocks().length; i++) {
			int index = glow.blocks()[i];
			int x = index & 15;
			int y = index >> 8;
			int z = index >> 4 & 15;
			pos.set(at.minBlockX() + x, at.minBlockY() + y, at.minBlockZ() + z);
			BlockState state = level.getBlockState(pos);
			int color = color(glow.brightness()[i] / 63F);
			for (AABB box : state.getShape(level, pos).toAabbs()) {
				for (Direction d : Direction.values()) {
					boolean flush = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(d.getAxis()) > 0.999 : box.min(d.getAxis()) < 0.001;
					if (!flush || !level.getBlockState(next.setWithOffset(pos, d)).isSolidRender()) {
						face(out, box, d, x, y, z, color);
					}
				}
			}
		}

		return out.toFloatArray();
	}

	private static void face(FloatArrayList out, AABB b, Direction d, int x, int y, int z, int color) {
		// Corners must run anticlockwise seen from outside, or the face is shaded as a back side.
		boolean turned = d == Direction.EAST || d == Direction.UP || d == Direction.NORTH;
		for (int corner = 0; corner < 4; corner++) {
			boolean first = (corner == 0 || corner == 3) != turned;
			boolean second = corner < 2;
			double cx = b.minX;
			double cy = b.minY;
			double cz = b.minZ;
			double u;
			double v;
			switch (d.getAxis()) {
				case X -> {
					cx = d.getStepX() > 0 ? b.maxX + LIFT : b.minX - LIFT;
					cy = second ? b.minY : b.maxY;
					cz = first ? b.minZ : b.maxZ;
					u = cz;
					v = cy;
				}
				case Y -> {
					cy = d.getStepY() > 0 ? b.maxY + LIFT : b.minY - LIFT;
					cx = first ? b.minX : b.maxX;
					cz = second ? b.minZ : b.maxZ;
					u = cx;
					v = cz;
				}
				default -> {
					cz = d.getStepZ() > 0 ? b.maxZ + LIFT : b.minZ - LIFT;
					cx = first ? b.minX : b.maxX;
					cy = second ? b.minY : b.maxY;
					u = cx;
					v = cy;
				}
			}

			out.add((float) (x + cx));
			out.add((float) (y + cy));
			out.add((float) (z + cz));
			out.add((float) u);
			out.add((float) v);
		}

		out.add(Float.intBitsToFloat(color));
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, float[] f) {
		for (int i = 0; i < f.length; i += STRIDE) {
			int color = Float.floatToRawIntBits(f[i + STRIDE - 1]);
			for (int v = i; v < i + 20; v += 5) {
				// Every face counts as facing up, because light is not shaded.
				buffer.addVertex(pose, f[v], f[v + 1], f[v + 2]).setColor(color).setUv(f[v + 3], f[v + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(FULL_BRIGHT).setNormal(pose, 0, 1, 0);
			}
		}
	}

	/** Dull red and faint at 0, through orange, to bright yellow-orange and nearly opaque at 1. */
	static int color(float heat) {
		float[][] stops = {{0, 40, 110, 8, 0}, {0.25F, 105, 190, 28, 4}, {0.6F, 165, 250, 92, 12}, {1, 215, 255, 170, 50}};
		int i = 1;
		while (i < stops.length - 1 && heat > stops[i][0]) {
			i++;
		}

		float t = Math.clamp((heat - stops[i - 1][0]) / (stops[i][0] - stops[i - 1][0]), 0, 1);
		int argb = 0;
		for (int c = 1; c < 5; c++) {
			argb = argb << 8 | Math.round(stops[i - 1][c] + (stops[i][c] - stops[i - 1][c]) * t);
		}

		return argb;
	}
}
