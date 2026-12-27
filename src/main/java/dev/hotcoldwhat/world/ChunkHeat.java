package dev.hotcoldwhat.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hotcoldwhat.HotColdWhat;
import dev.hotcoldwhat.sim.HeatSection;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

/**
 * The heat stored with a chunk. While the chunk is loaded this refers to the live sections, so whatever the simulation
 * has at the moment of saving is what gets saved.
 */
final class ChunkHeat {
	/** Deviations are stored in 1/16 °C. */
	private static final float SCALE = 16;
	private static final float WORTH_SAVING = 0.25F;

	record Saved(int y, ByteBuffer values) {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("y").forGetter(Saved::y), Codec.BYTE_BUFFER.fieldOf("t").forGetter(Saved::values)
		).apply(i, Saved::new));

		static Saved of(HeatSection s) {
			ByteBuffer buffer = ByteBuffer.allocate(HeatSection.VOLUME * 2);
			for (int i = 0; i < HeatSection.VOLUME; i++) {
				buffer.putShort((short) Math.clamp(Math.round(s.get(i) * SCALE), Short.MIN_VALUE, Short.MAX_VALUE));
			}

			return new Saved(s.y, buffer.flip());
		}

		float get(int index) {
			return this.values.getShort(this.values.position() + index * 2) / SCALE;
		}

		boolean isValid() {
			return this.values.remaining() == HeatSection.VOLUME * 2;
		}
	}

	private static final Codec<ChunkHeat> CODEC = Saved.CODEC.listOf().xmap(ChunkHeat::new, ChunkHeat::toSave);
	static final AttachmentType<ChunkHeat> TYPE = AttachmentRegistry.createPersistent(HotColdWhat.id("heat"), CODEC);

	/** Read from disk and not yet handed to the simulation. */
	List<Saved> pending;
	final Map<Integer, HeatSection> live = new HashMap<>();

	ChunkHeat(List<Saved> pending) {
		this.pending = List.copyOf(pending);
	}

	private List<Saved> toSave() {
		List<Saved> list = new ArrayList<>(this.pending);
		for (HeatSection s : this.live.values()) {
			if (s.maxAbs() > WORTH_SAVING) {
				list.add(Saved.of(s));
			}
		}

		return list;
	}
}
