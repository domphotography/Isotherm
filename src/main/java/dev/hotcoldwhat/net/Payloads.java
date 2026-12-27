package dev.hotcoldwhat.net;

import dev.hotcoldwhat.HotColdWhat;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class Payloads {
	private Payloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(HotColdWhat.id(name));
	}

	/**
	 * Server to client, about five times a second: how the player is doing.
	 *
	 * @param thirst  0 (parched) to 20
	 * @param updraft vertical speed of the air around the player in blocks per tick; 0 if thermals are off
	 * @param grip    how quickly a glider takes on that speed
	 * @param rules   bit n is rule n of ModRules.ALL
	 * @param year    0 to 4; the whole part is the season, starting with spring
	 */
	public record Status(int thirst, boolean maySprint, float updraft, float grip, int rules, int seasonLength, float year, boolean mayChangeRules) implements CustomPacketPayload {
		public static final Type<Status> TYPE = Payloads.type("status");
		public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Status::thirst, ByteBufCodecs.BOOL, Status::maySprint, ByteBufCodecs.FLOAT, Status::updraft,
				ByteBufCodecs.FLOAT, Status::grip, ByteBufCodecs.VAR_INT, Status::rules,
				ByteBufCodecs.VAR_INT, Status::seasonLength, ByteBufCodecs.FLOAT, Status::year, ByteBufCodecs.BOOL,
				Status::mayChangeRules, Status::new
		);

		@Override
		public Type<Status> type() {
			return TYPE;
		}
	}

	/** Server to client: what an infrared thermometer in the hand is pointed at. hit is false if nothing is in range. */
	public record Infrared(boolean hit, BlockPos pos, float temperature) implements CustomPacketPayload {
		public static final Type<Infrared> TYPE = Payloads.type("infrared");
		public static final StreamCodec<RegistryFriendlyByteBuf, Infrared> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, Infrared::hit, BlockPos.STREAM_CODEC, Infrared::pos, ByteBufCodecs.FLOAT, Infrared::temperature, Infrared::new
		);

		@Override
		public Type<Infrared> type() {
			return TYPE;
		}
	}

	/** Client to server: show the temperatures of all blocks within this radius (0 = stop). */
	public record OverlayRequest(int radius) implements CustomPacketPayload {
		public static final int MAX_RADIUS = 8;
		public static final Type<OverlayRequest> TYPE = Payloads.type("overlay_request");
		public static final StreamCodec<RegistryFriendlyByteBuf, OverlayRequest> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, OverlayRequest::radius, OverlayRequest::new);

		@Override
		public Type<OverlayRequest> type() {
			return TYPE;
		}
	}

	/** Server to client: a cube of temperatures in tenths of a degree, ordered by y, then z, then x. */
	public record Overlay(BlockPos center, int radius, short[] tenths) implements CustomPacketPayload {
		public static final Type<Overlay> TYPE = Payloads.type("overlay");
		public static final StreamCodec<RegistryFriendlyByteBuf, Overlay> CODEC = StreamCodec.of(Overlay::write, Overlay::read);

		private static void write(RegistryFriendlyByteBuf buf, Overlay o) {
			buf.writeBlockPos(o.center);
			buf.writeByte(o.radius);
			for (short t : o.tenths) {
				buf.writeShort(t);
			}
		}

		private static Overlay read(RegistryFriendlyByteBuf buf) {
			BlockPos center = buf.readBlockPos();
			int radius = Math.clamp(buf.readByte(), 0, OverlayRequest.MAX_RADIUS);
			int side = radius * 2 + 1;
			short[] tenths = new short[side * side * side];
			for (int i = 0; i < tenths.length; i++) {
				tenths[i] = buf.readShort();
			}

			return new Overlay(center, radius, tenths);
		}

		@Override
		public Type<Overlay> type() {
			return TYPE;
		}
	}

	/** Server to client: the glowing blocks of one chunk section, replacing what was known about it. */
	public record Glow(long section, short[] blocks, byte[] brightness) implements CustomPacketPayload {
		public static final Type<Glow> TYPE = Payloads.type("glow");
		public static final StreamCodec<RegistryFriendlyByteBuf, Glow> CODEC = StreamCodec.of(Glow::write, Glow::read);

		private static void write(RegistryFriendlyByteBuf buf, Glow g) {
			buf.writeLong(g.section);
			buf.writeVarInt(g.blocks.length);
			for (int i = 0; i < g.blocks.length; i++) {
				buf.writeShort(g.blocks[i]);
				buf.writeByte(g.brightness[i]);
			}
		}

		private static Glow read(RegistryFriendlyByteBuf buf) {
			long section = buf.readLong();
			int count = Math.clamp(buf.readVarInt(), 0, 4096);
			short[] blocks = new short[count];
			byte[] brightness = new byte[count];
			for (int i = 0; i < count; i++) {
				blocks[i] = buf.readShort();
				brightness[i] = buf.readByte();
			}

			return new Glow(section, blocks, brightness);
		}

		@Override
		public Type<Glow> type() {
			return TYPE;
		}
	}

	/** Client to server: days per season. */
	public record SetSeasonLength(int days) implements CustomPacketPayload {
		public static final Type<SetSeasonLength> TYPE = Payloads.type("set_season_length");
		public static final StreamCodec<RegistryFriendlyByteBuf, SetSeasonLength> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, SetSeasonLength::days, SetSeasonLength::new);

		@Override
		public Type<SetSeasonLength> type() {
			return TYPE;
		}
	}

	/** Client to server: switch rule number {@code rule} of ModRules.ALL. */
	public record SetRule(int rule, boolean on) implements CustomPacketPayload {
		public static final Type<SetRule> TYPE = Payloads.type("set_rule");
		public static final StreamCodec<RegistryFriendlyByteBuf, SetRule> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, SetRule::rule, ByteBufCodecs.BOOL, SetRule::on, SetRule::new);

		@Override
		public Type<SetRule> type() {
			return TYPE;
		}
	}
}
