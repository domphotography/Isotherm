package dev.hotcoldwhat.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hotcoldwhat.HotColdWhat;
import dev.hotcoldwhat.ModRules;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

/**
 * The calendar: one for all dimensions. It follows the day clock, so sleeping counts, and stands still while seasons are
 * off. Progress is stored as a share of the year, so changing the season length never makes the season jump.
 */
public final class Seasons {
	private static final int TICKS_PER_DAY = 24000;

	/**
	 * @param year  0 to 4; the whole part is the season (0 spring, 1 summer, 2 autumn, 3 winter)
	 * @param clock the day clock when this was last brought up to date
	 */
	private record Calendar(double year, long clock) {
		static final Codec<Calendar> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("year").forGetter(Calendar::year), Codec.LONG.fieldOf("clock").forGetter(Calendar::clock)
		).apply(i, Calendar::new));
	}

	private static final AttachmentType<Calendar> CALENDAR = AttachmentRegistry.createPersistent(HotColdWhat.id("calendar"), Calendar.CODEC);

	private Seasons() {
	}

	public static void init() {
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			ServerLevel level = server.overworld();
			long clock = level.getOverworldClockTime();
			Calendar old = level.getAttached(CALENDAR);
			if (old == null) {
				level.setAttached(CALENDAR, new Calendar(0, clock));
			} else if (clock != old.clock) {
				double passed = isOn(server) ? Math.max(0, clock - old.clock) / (double) TICKS_PER_DAY / length(server) : 0;
				level.setAttached(CALENDAR, new Calendar((old.year + passed) % 4, clock));
			}
		});
	}

	public static boolean isOn(MinecraftServer server) {
		return ModRules.on(server.overworld(), ModRules.SEASONS);
	}

	/** Days per season. */
	public static int length(MinecraftServer server) {
		return server.overworld().getGameRules().get(ModRules.SEASON_LENGTH);
	}

	/** 0 to 4, starting with spring. */
	public static float year(MinecraftServer server) {
		Calendar c = server.overworld().getAttached(CALENDAR);
		return c == null ? 0 : (float) c.year;
	}

	/** For tests. */
	public static void setYear(MinecraftServer server, double year) {
		server.overworld().setAttached(CALENDAR, new Calendar(year, server.overworld().getOverworldClockTime()));
	}

	/** -1 in the middle of winter, 1 in the middle of summer and 0 in the middle of spring and autumn. */
	static float shift(MinecraftServer server) {
		return isOn(server) ? shift(year(server)) : 0;
	}

	public static float shift(float year) {
		return Mth.sin((year - 0.5F) * Mth.HALF_PI);
	}
}
