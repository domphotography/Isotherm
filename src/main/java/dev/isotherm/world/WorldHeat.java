package dev.isotherm.world;

import dev.isotherm.Balance;
import dev.isotherm.Isotherm;
import dev.isotherm.ModRules;
import dev.isotherm.sim.HeatGrid;
import dev.isotherm.sim.HeatSection;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** The temperature of one level: the only entry point for the rest of the mod. */
public final class WorldHeat implements HeatGrid.Terrain {
	private static final Map<ServerLevel, WorldHeat> LEVELS = new IdentityHashMap<>();
	private static final int TICKS_PER_STEP = 4;
	private static final int DISCOVERY_INTERVAL = 10;
	private static final int REFRESH_INTERVAL = 600;
	private static final int WATCH_INTERVAL = 10;
	/** Snow and ice do not form where it is warmer than this. */
	private static final float KEEPS_CLEAR = 2;
	/** Seconds of melting undone per second. */
	private static final float FORGETTING = 0.5F;
	private static final int PLUME_SEARCH_DEPTH = 40;

	private final ServerLevel level;
	private Balance balance;
	private Materials materials;
	private Ambient ambient;
	private HeatGrid grid;
	private float lowestMelting;
	private boolean meltingAllowed;
	/** Sections already searched for heat sources. */
	private final LongOpenHashSet scanned = new LongOpenHashSet();
	/** Exposed glowing blocks per section, for the clients. */
	private final Long2ObjectOpenHashMap<Glow> glow = new Long2ObjectOpenHashMap<>();
	/** Seconds of being hot enough collected by blocks that can melt, by section and block index. */
	private final Map<HeatSection, Int2FloatOpenHashMap> melting = new IdentityHashMap<>();
	/** Sections with sources that have yet to be adjusted to the climate. */
	private final ArrayDeque<HeatSection> toRefresh = new ArrayDeque<>();
	private int ticks;
	private int stepAge = TICKS_PER_STEP;
	private boolean discovering;
	private boolean unloading;
	private @Nullable LevelChunk loadingChunk;
	private long nanosLastTick;

	private WorldHeat(ServerLevel level) {
		this.level = level;
		this.setUp();
	}

	private void setUp() {
		this.balance = Balance.get();
		this.materials = new Materials(this.balance);
		this.ambient = new Ambient(this.level, this.balance);
		this.grid = new HeatGrid(this, this.materials.table);
		this.lowestMelting = Float.MAX_VALUE;
		for (Balance.MeltingRule rule : this.balance.melting) {
			this.lowestMelting = Math.min(this.lowestMelting, rule.temperature());
		}

		this.glow.clear();
		this.melting.clear();
		this.toRefresh.clear();
	}

	public static void init() {
		// Touching the type registers it, which must happen before any chunk is read.
		Isotherm.LOGGER.debug("Heat is stored as {}", ChunkHeat.TYPE.identifier());
		ServerTickEvents.END_LEVEL_TICK.register(level -> of(level).tick());
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> of(level).chunkLoaded(chunk));
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> of(level).chunkUnloaded(chunk));
		for (GameRule<?> rule : List.of(ModRules.SEASONS, ModRules.SEASON_LENGTH)) {
			GameRuleEvents.changeCallback(rule).register((value, server) -> server.getAllLevels().forEach(level -> of(level).refreshSoon()));
		}

		ServerLevelEvents.UNLOAD.register((server, level) -> LEVELS.remove(level));
	}

	public static WorldHeat of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, WorldHeat::new);
	}

	/** Applies a changed balance file or changed block tags without losing the present temperatures. */
	public static void reloadAll(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			of(level).reload();
		}
	}

	private void reload() {
		List<HeatSection> old = List.copyOf(this.grid.sections());
		this.setUp();
		this.scanned.clear();
		for (HeatSection o : old) {
			LevelChunk chunk = this.level.getChunkSource().getChunkNow(o.x, o.z);
			if (chunk != null) {
				this.restore(chunk, o.x, o.y, o.z, o::get);
			}
		}
	}

	// ---- Asking for temperatures ----

	/** Temperature in °C of any block or air space. */
	public float temperature(BlockPos pos) {
		return this.ambient(pos) + this.deviation(pos);
	}

	public float ambient(BlockPos pos) {
		return this.ambient.at(pos, this.surface(pos.getX(), pos.getZ()));
	}

	/** How much warmer than ambient the place is. */
	public float deviation(BlockPos pos) {
		int x = SectionPos.blockToSectionCoord(pos.getX());
		int y = SectionPos.blockToSectionCoord(pos.getY());
		int z = SectionPos.blockToSectionCoord(pos.getZ());
		HeatSection s = this.grid.get(x, y, z);
		if (s != null) {
			return s.get(HeatSection.index(pos.getX(), pos.getY(), pos.getZ()));
		}

		// Not simulated: sources have their own temperature, and air far from any player gets the estimate for lava plumes.
		LevelChunk chunk = this.level.getChunkSource().getChunkNow(x, z);
		if (chunk == null || this.level.isOutsideBuildHeight(pos)) {
			return 0;
		}

		Materials.Info info = this.materials.get(chunk.getBlockState(pos));
		if (info.isSource()) {
			return this.sourceDeviation(info, pos);
		}

		return info.airlike() && !this.scanned.contains(HeatGrid.key(x, y, z)) ? this.plume(this.lavaBelow(chunk, pos)) : 0;
	}

	public float conductivity(BlockState state) {
		return this.materials.get(state).base().conductivity();
	}

	// ---- Changes in the world ----

	/** Called for every block change in a loaded chunk. */
	public void blockChanged(LevelChunk chunk, BlockPos pos, BlockState oldState, BlockState newState) {
		Materials.Info before = this.materials.get(oldState);
		Materials.Info after = this.materials.get(newState);
		int sx = chunk.getPos().x();
		int sz = chunk.getPos().z();
		int sy = SectionPos.blockToSectionCoord(pos.getY());
		ChunkHeat heat = chunk.getAttached(ChunkHeat.TYPE);
		if (heat != null) {
			int from = this.surface(chunk, pos.getX(), pos.getZ());
			for (HeatSection s : heat.live.values()) {
				s.skyFrom[(pos.getZ() & 15) << 4 | pos.getX() & 15] = Math.clamp(from - (s.y << 4), 0, 16);
			}
		}

		if (before.index() == after.index()) {
			return;
		}

		HeatSection s = this.grid.get(sx, sy, sz);
		if (s == null) {
			if (after.isSource()) {
				if (this.inRange(sx, sy, sz)) {
					this.activateWithSources(sx, sy, sz);
				} else {
					this.scanned.remove(HeatGrid.key(sx, sy, sz));
				}
			}

			return;
		}

		int index = HeatSection.index(pos.getX(), pos.getY(), pos.getZ());
		s.material[index] = after.index();
		if (after.isSource()) {
			s.set(index, this.sourceDeviation(after, pos));
			s.hasSources = true;
		} else if (after.airlike() && !before.airlike()) {
			s.set(index, this.surroundingAir(pos));
		} else if (!after.airlike() && before.airlike()) {
			s.set(index, 0);
		}

		this.grid.wake(s);
		for (int f = 0; f < 6; f++) {
			int nx = SectionPos.blockToSectionCoord(pos.getX() + (f == 0 ? -1 : f == 1 ? 1 : 0));
			int ny = SectionPos.blockToSectionCoord(pos.getY() + (f == 2 ? -1 : f == 3 ? 1 : 0));
			int nz = SectionPos.blockToSectionCoord(pos.getZ() + (f == 4 ? -1 : f == 5 ? 1 : 0));
			HeatSection n = nx == sx && ny == sy && nz == sz ? null : this.grid.get(nx, ny, nz);
			if (n != null) {
				this.grid.wake(n);
			}
		}
	}

	private float surroundingAir(BlockPos pos) {
		float sum = 0;
		int count = 0;
		for (Direction d : Direction.values()) {
			BlockPos p = pos.relative(d);
			HeatSection s = this.grid.get(SectionPos.blockToSectionCoord(p.getX()), SectionPos.blockToSectionCoord(p.getY()), SectionPos.blockToSectionCoord(p.getZ()));
			int index = HeatSection.index(p.getX(), p.getY(), p.getZ());
			if (s != null && this.materials.table.isAirlike(s.material[index])) {
				sum += s.get(index);
				count++;
			}
		}

		return count == 0 ? 0 : sum / count;
	}

	private void chunkLoaded(LevelChunk chunk) {
		ChunkHeat heat = chunk.getAttached(ChunkHeat.TYPE);
		if (heat != null) {
			List<ChunkHeat.Saved> pending = heat.pending;
			heat.pending = List.of();
			for (ChunkHeat.Saved saved : pending) {
				if (saved.isValid()) {
					this.restore(chunk, chunk.getPos().x(), saved.y(), chunk.getPos().z(), saved::get);
				}
			}
		}
	}

	private interface Values {
		float get(int index);
	}

	private void restore(LevelChunk chunk, int x, int y, int z, Values values) {
		HeatSection s = new HeatSection(x, y, z);
		if (!this.fill(chunk, s)) {
			return;
		}

		for (int i = 0; i < HeatSection.VOLUME; i++) {
			if (!this.materials.table.isSource(s.material[i])) {
				s.set(i, values.get(i));
			}
		}

		this.loadingChunk = chunk;
		this.grid.add(s);
		this.loadingChunk = null;
	}

	private void chunkUnloaded(LevelChunk chunk) {
		int x = chunk.getPos().x();
		int z = chunk.getPos().z();
		for (int y = this.level.getMinSectionY(); y <= this.level.getMaxSectionY(); y++) {
			this.scanned.remove(HeatGrid.key(x, y, z));
		}

		ChunkHeat heat = chunk.getAttached(ChunkHeat.TYPE);
		if (heat != null) {
			// The attachment keeps the sections, because the chunk may be saved after this.
			this.unloading = true;
			List.copyOf(heat.live.values()).forEach(this.grid::remove);
			this.unloading = false;
		}
	}

	// ---- Simulation ----

	private void tick() {
		long start = System.nanoTime();
		if (this.level.tickRateManager().runsNormally()) {
			if (this.ticks % DISCOVERY_INTERVAL == 0) {
				this.grid.updateRanges();
				this.discovering = true;
			}

			if (this.discovering) {
				this.discovering = !this.discover(start + this.balance.budgetNanos / 2);
			}

			if (this.ticks % REFRESH_INTERVAL == REFRESH_INTERVAL - 1) {
				this.refreshSoon();
			}

			while (!this.toRefresh.isEmpty() && System.nanoTime() - start < this.balance.budgetNanos / 2) {
				this.refresh(this.toRefresh.poll());
			}

			this.watchHotBlocks();

			if (this.ticks % 100 == 50) {
				this.markUnsaved();
			}

			this.ticks++;
			this.stepAge++;
			if (!this.grid.isStepping() && this.stepAge >= TICKS_PER_STEP) {
				this.grid.beginStep();
				this.stepAge = 0;
			}

			int quota = Math.max(4, (this.grid.queueSize() + TICKS_PER_STEP - 1) / TICKS_PER_STEP);
			this.grid.work(Math.max(0, this.balance.budgetNanos - (System.nanoTime() - start)), quota);
		}

		this.nanosLastTick = System.nanoTime() - start;
	}

	/** Finds heat sources in sections that have just come into range. Returns false if time ran out before the end. */
	private boolean discover(long deadline) {
		int r = this.balance.rangeChunks;
		int v = this.balance.rangeSectionsVertical;
		for (ServerPlayer player : this.level.players()) {
			SectionPos center = SectionPos.of(player);
			for (int x = center.x() - r; x <= center.x() + r; x++) {
				for (int z = center.z() - r; z <= center.z() + r; z++) {
					LevelChunk chunk = this.level.getChunkSource().getChunkNow(x, z);
					if (chunk == null) {
						continue;
					}

					for (int y = Math.max(center.y() - v, this.level.getMinSectionY()); y <= Math.min(center.y() + v, this.level.getMaxSectionY()); y++) {
						if (this.scanned.add(HeatGrid.key(x, y, z))) {
							LevelChunkSection section = chunk.getSection(this.level.getSectionIndexFromSectionY(y));
							if (!section.hasOnlyAir() && this.grid.get(x, y, z) == null && section.maybeHas(b -> this.materials.get(b).isSource())) {
								this.activateWithSources(x, y, z);
								if (System.nanoTime() > deadline) {
									return false;
								}
							}
						}
					}
				}
			}
		}

		return true;
	}

	/** Starts simulating a section unless all its sources merely match the climate, like ice in a frozen biome. */
	private void activateWithSources(int x, int y, int z) {
		HeatSection s = new HeatSection(x, y, z);
		if (this.load(s) && s.hasSources && s.maxAbs() > this.balance.sim.spreadThreshold()) {
			this.grid.add(s);
		}
	}

	/** Follows the climate: a source's deviation changes with day and night even though its temperature does not. */
	public void refreshSoon() {
		this.scanned.clear();
		this.toRefresh.clear();
		this.toRefresh.addAll(this.grid.sections());
	}

	private void refresh(HeatSection s) {
		if (this.grid.get(s.x, s.y, s.z) == s) {
			LevelChunk chunk = s.hasSources && s.isInRange() ? this.level.getChunkSource().getChunkNow(s.x, s.z) : null;
			if (chunk == null) {
				return;
			}

			boolean any = false;
			boolean changed = false;
			LevelChunkSection section = chunk.getSection(this.level.getSectionIndexFromSectionY(s.y));
			for (int i = 0; i < HeatSection.VOLUME; i++) {
				if (this.materials.table.isSource(s.material[i])) {
					any = true;
					BlockPos pos = position(s, i);
					Materials.Info info = this.materials.get(section.getBlockState(i & 15, i >> 8, i >> 4 & 15));
					float now = this.sourceDeviation(info, pos);
					float old = s.get(i);
					if (info.isSource() && Math.abs(now - old) > Math.max(0.5F, Math.abs(old) * 0.02F)) {
						s.set(i, now);
						changed = true;
					}
				}
			}

			s.hasSources = any;
			if (changed || !any) {
				this.grid.wake(s);
			}
		}
	}

	/** What clients need to draw glowing blocks: block indices and a brightness from 1 to 63 for each. */
	public record Glow(short[] blocks, byte[] brightness) {
	}

	public Long2ObjectMap<Glow> glow() {
		return this.glow;
	}

	/** Looks after glowing and melting blocks. Every section gets its turn twice a second. */
	private void watchHotBlocks() {
		this.meltingAllowed = ModRules.on(this.level, ModRules.MELTING);
		List<BlockPos> done = null;
		for (HeatSection s : this.grid.sections()) {
			if (s.isInRange() && Math.floorMod(s.x * 3 + s.y * 5 + s.z * 7 + this.ticks, WATCH_INTERVAL) == 0) {
				done = this.watch(s, done);
			}
		}

		if (done != null) {
			for (BlockPos pos : done) {
				this.melt(pos);
			}
		}
	}

	private @Nullable List<BlockPos> watch(HeatSection s, @Nullable List<BlockPos> done) {
		Balance.Glow rule = this.balance.glow;
		Int2FloatOpenHashMap progress = this.melting.get(s);
		ShortArrayList blocks = null;
		ByteArrayList brightness = null;
		// No climate is hotter than 60 degrees, which rules out nearly all blocks without looking at their climate.
		float interesting = Math.min(rule.from(), this.lowestMelting) - 60;
		for (int i = 0; i < HeatSection.VOLUME; i++) {
			float deviation = s.get(i);
			int material = s.material[i] & 0xFF;
			int thaws = this.materials.thawing[material];
			if (thaws >= 0 && this.meltingAllowed) {
				Balance.ThawingRule thawing = this.balance.thawing.get(thaws);
				float excess = this.warmthAround(s, i) - thawing.above();
				if (excess > 0) {
					if (progress == null) {
						this.melting.put(s, progress = new Int2FloatOpenHashMap());
					}

					float rate = (float) Math.min(8, Math.pow(2, excess / thawing.twiceAsFastPer()));
					if (progress.addTo(i, (rate + FORGETTING) * WATCH_INTERVAL / 20F) > thawing.seconds()) {
						done = done == null ? new ArrayList<>() : done;
						done.add(position(s, i));
					}
				}

				continue;
			}

			if (deviation <= interesting || !this.materials.glows[material] && this.materials.melting[material] < 0) {
				continue;
			}

			BlockPos pos = position(s, i);
			float temperature = deviation + this.ambient(pos);
			if (this.materials.glows[material] && temperature >= rule.from() && this.exposed(s, i)) {
				if (blocks == null) {
					blocks = new ShortArrayList();
					brightness = new ByteArrayList();
				}

				blocks.add((short) i);
				brightness.add((byte) Math.clamp(1 + Math.round(62 * (temperature - rule.from()) / (rule.full() - rule.from())), 1, 63));
			}

			int melts = this.materials.melting[material];
			if (melts >= 0 && this.meltingAllowed && temperature >= this.balance.melting.get(melts).temperature()) {
				Balance.MeltingRule m = this.balance.melting.get(melts);
				if (progress == null) {
					this.melting.put(s, progress = new Int2FloatOpenHashMap());
				}

				// What is subtracted here is what every block in the list loses below.
				float rate = (float) Math.pow(2, (temperature - m.temperature()) / m.twiceAsFastPer());
				if (progress.addTo(i, (rate + FORGETTING) * WATCH_INTERVAL / 20F) > m.seconds()) {
					done = done == null ? new ArrayList<>() : done;
					done.add(pos);
				}
			}
		}

		if (progress != null) {
			progress.replaceAll((i, seconds) -> seconds - FORGETTING * WATCH_INTERVAL / 20F);
			progress.values().removeIf(seconds -> seconds <= 0);
			if (progress.isEmpty()) {
				this.melting.remove(s);
			}
		}

		long key = SectionPos.asLong(s.x, s.y, s.z);
		if (blocks == null) {
			this.glow.remove(key);
		} else {
			Glow old = this.glow.get(key);
			Glow now = new Glow(blocks.toShortArray(), brightness.toByteArray());
			if (old == null || !Arrays.equals(old.blocks, now.blocks) || !Arrays.equals(old.brightness, now.brightness)) {
				this.glow.put(key, now);
			}
		}

		return done;
	}

	/** Whether a block touches air, as far as its own section can tell. */
	private boolean exposed(HeatSection s, int i) {
		int x = i & 15;
		int y = i >> 8;
		int z = i >> 4 & 15;
		return x == 0 || x == 15 || y == 0 || y == 15 || z == 0 || z == 15 || this.materials.table.isAirlike(s.material[i - 1])
				|| this.materials.table.isAirlike(s.material[i + 1]) || this.materials.table.isAirlike(s.material[i - 16])
				|| this.materials.table.isAirlike(s.material[i + 16]) || this.materials.table.isAirlike(s.material[i - 256])
				|| this.materials.table.isAirlike(s.material[i + 256]);
	}

	/**
	 * The warmer of the climate and the warmest thing touching a piece of ice or snow. Seasons do not count, and where the
	 * game itself lets snow lie the climate never does, so that natural snow stays all year.
	 */
	private float warmthAround(HeatSection s, int i) {
		float warmest = -1000;
		boolean open = false;
		BlockPos pos = position(s, i);
		for (Direction d : Direction.values()) {
			int x = (i & 15) + d.getStepX();
			int y = (i >> 8) + d.getStepY();
			int z = (i >> 4 & 15) + d.getStepZ();
			boolean inside = (x & 15) == x && (y & 15) == y && (z & 15) == z;
			int index = HeatSection.index(x, y, z);
			HeatSection n = inside ? s : this.grid.get(s.x + (x >> 4), s.y + (y >> 4), s.z + (z >> 4));
			warmest = Math.max(warmest, n == null ? 0 : n.get(index));
			open |= n == null || this.materials.table.isAirlike(n.material[index]);
		}

		// The inside of a snow field needs no closer look.
		if (warmest < 1 && !open) {
			return -1000;
		}

		float climate = this.ambient.at(pos, this.surface(pos.getX(), pos.getZ()), false);
		if (this.level.getBiome(pos).value().coldEnoughToSnow(pos, this.level.getSeaLevel())) {
			climate = Math.min(climate, -1);
		}

		return climate + Math.max(0, warmest);
	}

	/** Whether something heats this place enough to keep ice and snow from forming. */
	public boolean keptWarm(BlockPos pos) {
		HeatSection s = this.grid.get(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()), SectionPos.blockToSectionCoord(pos.getZ()));
		return s != null && this.warmthAround(s, HeatSection.index(pos.getX(), pos.getY(), pos.getZ())) > KEEPS_CLEAR;
	}

	private void melt(BlockPos pos) {
		BlockState state = this.level.getBlockState(pos);
		int material = this.materials.get(state).index() & 0xFF;
		int rule = this.materials.melting[material];
		int thaws = this.materials.thawing[material];
		HeatSection s = this.grid.get(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()), SectionPos.blockToSectionCoord(pos.getZ()));
		Int2FloatOpenHashMap progress = s == null ? null : this.melting.get(s);
		if (progress != null) {
			progress.remove(HeatSection.index(pos.getX(), pos.getY(), pos.getZ()));
		}

		if (thaws >= 0) {
			this.level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(state));
			Block to = BuiltInRegistries.BLOCK.getValue(Identifier.parse(this.balance.thawing.get(thaws).to()));
			if (state.hasProperty(SnowLayerBlock.LAYERS) && state.getValue(SnowLayerBlock.LAYERS) > 1) {
				this.level.setBlockAndUpdate(pos, state.setValue(SnowLayerBlock.LAYERS, state.getValue(SnowLayerBlock.LAYERS) - 1));
			} else if (to == Blocks.WATER && this.level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)) {
				this.level.removeBlock(pos, false);
			} else {
				this.level.setBlockAndUpdate(pos, to.defaultBlockState());
			}
		} else if (rule >= 0) {
			Block to = BuiltInRegistries.BLOCK.getValue(Identifier.parse(this.balance.melting.get(rule).to()));
			this.level.setBlockAndUpdate(pos, to.defaultBlockState());
			this.level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 1.6F);
		}
	}

	/** Progress of a block that is melting, in seconds. */
	public float meltingProgress(BlockPos pos) {
		HeatSection s = this.grid.get(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()), SectionPos.blockToSectionCoord(pos.getZ()));
		Int2FloatOpenHashMap progress = s == null ? null : this.melting.get(s);
		return progress == null ? 0 : progress.get(HeatSection.index(pos.getX(), pos.getY(), pos.getZ()));
	}

	private float sourceDeviation(Materials.Info info, BlockPos pos) {
		float deviation = info.source() - this.ambient(pos);
		return info.coldSource() ? Math.min(0, deviation) : Math.max(0, deviation);
	}

	@Override
	public boolean inRange(int x, int y, int z) {
		for (ServerPlayer player : this.level.players()) {
			if (Math.abs(SectionPos.blockToSectionCoord(player.getBlockX()) - x) <= this.balance.rangeChunks
					&& Math.abs(SectionPos.blockToSectionCoord(player.getBlockZ()) - z) <= this.balance.rangeChunks
					&& Math.abs(SectionPos.blockToSectionCoord(player.getBlockY()) - y) <= this.balance.rangeSectionsVertical) {
				return true;
			}
		}

		return false;
	}

	@Override
	public boolean load(HeatSection s) {
		LevelChunk chunk = this.level.getChunkSource().getChunkNow(s.x, s.z);
		if (chunk == null || !this.fill(chunk, s)) {
			return false;
		}

		this.seedPlumes(chunk, s);
		return true;
	}

	private boolean fill(LevelChunk chunk, HeatSection s) {
		if (s.y < this.level.getMinSectionY() || s.y > this.level.getMaxSectionY()) {
			return false;
		}

		LevelChunkSection section = chunk.getSection(this.level.getSectionIndexFromSectionY(s.y));
		if (!section.hasOnlyAir()) {
			for (int i = 0; i < HeatSection.VOLUME; i++) {
				Materials.Info info = this.materials.get(section.getBlockState(i & 15, i >> 8, i >> 4 & 15));
				s.material[i] = info.index();
				if (info.isSource()) {
					s.set(i, this.sourceDeviation(info, position(s, i)));
					s.hasSources = true;
				}
			}
		}

		for (int c = 0; c < 256; c++) {
			s.skyFrom[c] = Math.clamp(this.surface(chunk, c & 15, c >> 4) - (s.y << 4), 0, 16);
		}

		return true;
	}

	/** Air over lava starts out warm, as if the lava had been there for a while, so thermals exist when a glider arrives. */
	private void seedPlumes(LevelChunk chunk, HeatSection s) {
		for (int c = 0; c < 256; c++) {
			BlockPos bottom = position(s, c);
			int height = this.lavaBelow(chunk, bottom);
			for (int y = 0; y < 16; y++) {
				int i = y << 8 | c;
				if (this.materials.table.isAirlike(s.material[i])) {
					if (height > 0) {
						s.set(i, this.plume(height++));
					}
				} else {
					height = chunk.getBlockState(position(s, i)).getFluidState().is(FluidTags.LAVA) ? 1 : 0;
				}
			}
		}
	}

	/** Distance down to lava with only air in between, or 0. */
	private int lavaBelow(LevelChunk chunk, BlockPos pos) {
		BlockPos.MutableBlockPos p = pos.mutable();
		for (int d = 1; d <= PLUME_SEARCH_DEPTH; d++) {
			p.move(0, -1, 0);
			if (this.level.isOutsideBuildHeight(p)) {
				return 0;
			}

			LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(p.getY()));
			if (section.hasOnlyAir()) {
				continue;
			}

			BlockState state = section.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
			if (state.getFluidState().is(FluidTags.LAVA)) {
				return d;
			}

			if (!this.materials.get(state).airlike()) {
				return 0;
			}
		}

		return 0;
	}

	private float plume(int height) {
		return height <= 0 ? 0 : this.balance.thermals.plumeAtLava() * (float) Math.exp(-height / this.balance.thermals.plumeHeight());
	}

	private static BlockPos position(HeatSection s, int index) {
		return new BlockPos((s.x << 4) + (index & 15), (s.y << 4) + (index >> 8), (s.z << 4) + (index >> 4 & 15));
	}

	private int surface(int x, int z) {
		LevelChunk chunk = this.level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
		return chunk == null ? this.level.getSeaLevel() : this.surface(chunk, x, z);
	}

	private int surface(LevelChunk chunk, int x, int z) {
		return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
	}

	@Override
	public void added(HeatSection section) {
		LevelChunk chunk = this.loadingChunk != null ? this.loadingChunk : this.level.getChunkSource().getChunkNow(section.x, section.z);
		if (chunk != null) {
			chunk.getAttachedOrCreate(ChunkHeat.TYPE, () -> new ChunkHeat(List.of())).live.put(section.y, section);
			chunk.markUnsaved();
		}
	}

	@Override
	public void removed(HeatSection section) {
		this.glow.remove(SectionPos.asLong(section.x, section.y, section.z));
		this.melting.remove(section);
		if (!this.unloading) {
			LevelChunk chunk = this.level.getChunkSource().getChunkNow(section.x, section.z);
			ChunkHeat heat = chunk == null ? null : chunk.getAttached(ChunkHeat.TYPE);
			if (heat != null) {
				heat.live.remove(section.y, section);
				chunk.markUnsaved();
			}
		}
	}

	/** Makes sure that everything that is changing right now is written by the next save. */
	private void markUnsaved() {
		for (HeatSection s : this.grid.sections()) {
			if (s.isAwake()) {
				LevelChunk chunk = this.level.getChunkSource().getChunkNow(s.x, s.z);
				if (chunk != null) {
					chunk.markUnsaved();
				}
			}
		}
	}

	// ---- Diagnostics ----

	public String stats() {
		return "%d sections, %d awake, step %d, %.2f ms last tick".formatted(
				this.grid.sections().size(), this.grid.awakeCount(), this.grid.stepCount(), this.nanosLastTick / 1.0E6);
	}

	public long nanosLastTick() {
		return this.nanosLastTick;
	}

	public int sectionCount() {
		return this.grid.sections().size();
	}

	public int awakeCount() {
		return this.grid.awakeCount();
	}
}
