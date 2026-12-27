package dev.isotherm.world;

import dev.isotherm.Balance;
import dev.isotherm.sim.Material;
import dev.isotherm.sim.MaterialTable;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Works out the thermal properties of block states from the balance file. */
public final class Materials {
	/** @param base what the block is made of, ignoring that it may be a source */
	public record Info(byte index, Material base, float source, boolean coldSource, boolean airlike) {
		public boolean isSource() {
			return !Float.isNaN(this.source);
		}
	}

	private final Balance balance;
	public final MaterialTable table;
	/** By material index: whether it glows when hot, and which melting rule applies (-1 for none). */
	final boolean[] glows = new boolean[256];
	final byte[] melting = new byte[256];
	/** Which thawing rule applies (-1 for none). */
	final byte[] thawing = new byte[256];
	private final Map<BlockState, Info> cache = new IdentityHashMap<>();

	public Materials(Balance balance) {
		this.balance = balance;
		this.table = new MaterialTable(balance.sim);
		Arrays.fill(this.melting, (byte) -1);
		Arrays.fill(this.thawing, (byte) -1);
	}

	/** Server thread only. */
	public Info get(BlockState state) {
		Info info = this.cache.get(state);
		if (info == null) {
			info = this.compute(state);
			this.cache.put(state, info);
		}

		return info;
	}

	private Info compute(BlockState state) {
		if (state.isAir()) {
			return new Info((byte) 0, Material.air(), Float.NaN, false, true);
		}

		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		boolean airlike = isAirlike(state);
		Material base = airlike ? Material.air() : this.base(state, id);
		for (Balance.SourceRule rule : this.balance.sources) {
			boolean lit = !rule.lit() || state.getOptionalValue(BlockStateProperties.LIT).orElse(false);
			if (lit && matchesAny(rule.blocks(), state, id)) {
				// The table does not hold cold sources' temperature: it depends on the climate and is set per cell.
				int thaws = -1;
				for (int i = 0; i < this.balance.thawing.size() && thaws < 0; i++) {
					thaws = matchesAny(this.balance.thawing.get(i).blocks(), state, id) ? i : -1;
				}

				byte index = this.table.intern(Material.source("source" + (thaws < 0 ? "" : thaws), rule.temperature(), rule.power()));
				this.thawing[index & 0xFF] = (byte) thaws;
				return new Info(index, airlike ? this.base(state, id) : base, rule.temperature(), rule.cold(), false);
			}
		}

		int melts = -1;
		for (int i = 0; i < this.balance.melting.size() && melts < 0; i++) {
			melts = matchesAny(this.balance.melting.get(i).blocks(), state, id) ? i : -1;
		}

		boolean glows = !airlike && matchesAny(this.balance.glow.blocks(), state, id);
		if (glows || melts >= 0) {
			// A name of its own gives it an index of its own.
			base = Material.solid((glows ? "glowing" : "") + (melts >= 0 ? "melting" + melts : ""), base.conductivity(), base.capacity());
		}

		byte index = this.table.intern(base);
		this.glows[index & 0xFF] = glows;
		this.melting[index & 0xFF] = (byte) melts;
		return new Info(index, base, Float.NaN, false, airlike);
	}

	private Material base(BlockState state, String id) {
		if (state.getFluidState().is(FluidTags.WATER) && (state.getBlock() instanceof LiquidBlock || isAirlikeShape(state))) {
			return Material.solid("water", this.balance.water.conductivity(), this.balance.water.capacity());
		}

		for (Balance.MaterialRule rule : this.balance.materials) {
			if (matchesAny(rule.blocks(), state, id)) {
				return Material.solid("solid", rule.conductivity(), rule.capacity());
			}
		}

		return Material.solid("solid", 0.016F, 2.6F);
	}

	private static boolean matchesAny(List<String> patterns, BlockState state, String id) {
		for (String pattern : patterns) {
			if (pattern.startsWith("#")) {
				if (state.is(TagKey.create(Registries.BLOCK, Identifier.parse(pattern.substring(1))))) {
					return true;
				}
			} else if (Balance.matches(pattern, id)) {
				return true;
			}
		}

		return false;
	}

	/** Air passes through open doors, fences, torches, plants and the like, but not through closed doors or glass panes. */
	private static boolean isAirlike(BlockState state) {
		return state.getFluidState().isEmpty() && isAirlikeShape(state);
	}

	private static boolean isAirlikeShape(BlockState state) {
		if (state.hasProperty(BlockStateProperties.OPEN)) {
			return state.getValue(BlockStateProperties.OPEN);
		}

		if (state.getBlock() instanceof IronBarsBlock) {
			return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("bars");
		}

		VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		double volume = 0;
		for (AABB box : shape.toAabbs()) {
			volume += box.getXsize() * box.getYsize() * box.getZsize();
		}

		return volume < 0.3;
	}
}
