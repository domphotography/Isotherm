package dev.hotcoldwhat.sim;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HeatRulesTest {
	private static void show(String name, Object... values) {
		StringBuilder b = new StringBuilder("[numbers] ").append(name).append(':');
		for (Object v : values) {
			b.append(' ').append(v instanceof Float f ? String.format("%.1f", f) : v);
		}

		System.out.println(b);
	}

	@Test
	void undisturbedWorldCostsNothing() {
		Box box = new Box().set(0, 0, 0, Box.STONE).start().run(5);
		assertEquals(0, box.grid.sections().size());
	}

	@Test
	void ceilingWarmsBeforeFloor() {
		Box box = new Box().room(0, 0, 0, 8, 5, 8, Box.STONE).set(4, 1, 4, Box.CAMPFIRE).start();
		for (int second = 2; second <= 40; second += 2) {
			box.run(2);
			float floor = box.layer(1, 7, 1, 1, 7);
			float ceiling = box.layer(1, 7, 4, 1, 7);
			if (second % 10 == 0 || second == 2) {
				show("room after " + second + "s, floor to ceiling", floor, box.layer(1, 7, 2, 1, 7), box.layer(1, 7, 3, 1, 7), ceiling);
			}

			assertTrue(ceiling > floor, "at " + second + "s: ceiling " + ceiling + ", floor " + floor);
		}

		box.run(300);
		show("room after 5 min, floor and ceiling", box.layer(1, 7, 1, 1, 7), box.layer(1, 7, 4, 1, 7), "corner", box.temp(1, 1, 1), box.temp(1, 4, 1));
		assertTrue(box.layer(1, 7, 1, 1, 7) > 5, "one campfire should make a small stone room comfortable");
	}

	@Test
	void openingInTheRoofLetsHeatOut() {
		Box closed = new Box().room(0, 0, 0, 8, 5, 8, Box.STONE).set(4, 1, 4, Box.CAMPFIRE).start().run(120);
		Box open = new Box().room(0, 0, 0, 8, 5, 8, Box.STONE).set(4, 1, 4, Box.CAMPFIRE).set(2, 5, 2, Box.AIR).set(2, 5, 3, Box.AIR).set(3, 5, 2, Box.AIR).set(3, 5, 3, Box.AIR);
		open.skyFrom = 6;
		open.start().run(120);
		show("closed and open roof, ceiling", closed.layer(1, 7, 4, 1, 7), open.layer(1, 7, 4, 1, 7));
		assertTrue(open.layer(1, 7, 4, 1, 7) < closed.layer(1, 7, 4, 1, 7) * 0.8F);
		assertTrue(open.temp(2, 7, 2) > 2, "warm air should rise out of the hole");
	}

	@Test
	void wallsStopAir() {
		Box box = new Box().room(0, 0, 0, 12, 5, 8, Box.STONE).set(3, 1, 4, Box.CAMPFIRE);
		for (int y = 1; y < 5; y++) {
			for (int z = 1; z < 8; z++) {
				box.set(6, y, z, Box.STONE);
			}
		}

		box.start().run(90);
		show("heated and separate room", box.layer(1, 5, 4, 1, 7), box.layer(7, 11, 4, 1, 7));
		assertTrue(box.layer(7, 11, 4, 1, 7) < box.layer(1, 5, 4, 1, 7) * 0.25F);
	}

	@Test
	void woolKeepsARoomWarmerThanStone() {
		Box stone = new Box().room(0, 0, 0, 8, 5, 8, Box.STONE).set(4, 1, 4, Box.CAMPFIRE).start().run(300);
		Box wool = new Box().room(0, 0, 0, 8, 5, 8, Box.WOOL).set(4, 1, 4, Box.CAMPFIRE).start().run(300);
		show("stone and wool room", stone.layer(1, 7, 2, 1, 7), wool.layer(1, 7, 2, 1, 7));
		assertTrue(wool.layer(1, 7, 2, 1, 7) > stone.layer(1, 7, 2, 1, 7) * 1.3F);
	}

	private static Box chain(Material material) {
		Box box = new Box();
		box.skyFrom = 1;
		for (int x = 1; x <= 14; x++) {
			box.set(x, 0, 0, material);
		}

		for (int x = -1; x <= 15; x++) {
			for (int z = -1; z <= 1; z++) {
				box.set(x, -1, z, Box.STONE);
				if (z != 0) {
					box.set(x, 0, z, Box.STONE);
				}
			}
		}

		return box.set(0, 0, 0, Box.LAVA).start();
	}

	@Test
	void heatWeakensAlongACopperChain() {
		Box box = chain(Box.COPPER);
		for (int seconds : new int[]{15, 45, 60, 180}) {
			box.run(seconds);
			show("copper chain +" + seconds + "s", box.temp(1, 0, 0), box.temp(2, 0, 0), box.temp(3, 0, 0), box.temp(4, 0, 0), box.temp(6, 0, 0),
					box.temp(8, 0, 0), box.temp(10, 0, 0), box.temp(14, 0, 0));
		}

		for (int x = 1; x < 14; x++) {
			assertTrue(box.temp(x, 0, 0) > box.temp(x + 1, 0, 0), "block " + x);
		}

		assertTrue(box.temp(1, 0, 0) > 300);
		assertTrue(box.temp(14, 0, 0) < 60);
	}

	@Test
	void copperCarriesHeatFartherThanStoneAndWood() {
		Box copper = chain(Box.COPPER).run(300);
		Box stone = chain(Box.STONE).run(300);
		Box wood = chain(Box.WOOD).run(300);
		show("block 1 and 4: copper, stone, wood", copper.temp(1, 0, 0), copper.temp(4, 0, 0), stone.temp(1, 0, 0), stone.temp(4, 0, 0), wood.temp(1, 0, 0),
				wood.temp(4, 0, 0));
		assertTrue(copper.temp(4, 0, 0) > stone.temp(4, 0, 0) * 3);
		assertTrue(stone.temp(1, 0, 0) > wood.temp(1, 0, 0));
	}

	@Test
	void airAboveALavaLakeFormsAThermal() {
		Box box = new Box();
		box.skyFrom = 1;
		for (int x = -20; x <= 20; x++) {
			for (int z = -20; z <= 20; z++) {
				box.set(x, 0, z, Math.abs(x) < 8 && Math.abs(z) < 8 ? Box.LAVA : Box.STONE);
			}
		}

		box.start().run(60);
		show("above lava at 1 2 5 10 20 30 40", box.temp(0, 1, 0), box.temp(0, 2, 0), box.temp(0, 5, 0), box.temp(0, 10, 0), box.temp(0, 20, 0),
				box.temp(0, 30, 0), box.temp(0, 40, 0), "beside", box.temp(10, 1, 0), box.temp(12, 1, 0), box.temp(12, 10, 0), "shore", box.temp(8, 0, 0),
				box.temp(9, 0, 0), box.temp(10, 0, 0));
		assertTrue(box.temp(0, 10, 0) > 15);
		assertTrue(box.temp(0, 10, 0) > box.temp(0, 30, 0));
		assertTrue(box.temp(0, 10, 0) > box.temp(16, 10, 0) * 3);
	}

	@Test
	void coldAirSinksAndStaysDown() {
		Material ice = Material.source("ice", -30, 0.04F);
		Box box = new Box().room(0, 0, 0, 8, 8, 8, Box.WOOL).set(4, 7, 4, ice).start().run(60);
		show("ice under ceiling, floor and ceiling", box.layer(1, 7, 1, 1, 7), box.layer(1, 7, 7, 1, 7), "corner", box.temp(1, 1, 1), box.temp(1, 7, 1));
		assertTrue(box.temp(1, 1, 1) < box.temp(1, 7, 1) - 0.1F, "cold air should pool at the floor");
	}

	@Test
	void nothingOvershootsAndHeatIsNotInvented() {
		Box box = new Box().room(0, 0, 0, 8, 5, 8, Box.COPPER).set(4, 1, 4, Box.LAVA).start();
		for (int i = 0; i < 300; i++) {
			box.grid.stepNow();
			for (HeatSection s : box.grid.sections()) {
				for (int c = 0; c < HeatSection.VOLUME; c++) {
					assertTrue(s.current[c] >= -0.001F && s.current[c] <= 1100.001F, "value " + s.current[c]);
				}
			}
		}
	}

	@Test
	void settledHeatSleepsAndWakesAgain() {
		Box box = new Box().set(4, 1, 4, Box.CAMPFIRE);
		box.skyFrom = 0;
		box.start().run(240);
		show("open campfire: sections, awake, above", box.grid.sections().size(), box.grid.awakeCount(), box.temp(4, 2, 4), box.temp(4, 6, 4), "beside",
				box.temp(5, 1, 4), box.temp(6, 1, 4));
		for (HeatSection h : box.grid.sections()) {
			show("  section " + h.y + " last change, largest", h.maxDelta * 1000, h.maxAbs);
		}

		assertEquals(0, box.grid.awakeCount());
		assertTrue(box.temp(4, 2, 4) > 1);

		// Put the fire out: the section wakes, cools down and disappears.
		HeatSection s = box.grid.get(0, 0, 0);
		int i = HeatSection.index(4, 1, 4);
		s.material[i] = 0;
		s.hasSources = false;
		box.grid.wake(s);
		box.run(240);
		assertEquals(0, box.grid.sections().size());
	}

	@Test
	void sectionsOutOfRangeAreFrozenInTime() {
		Box box = new Box().set(4, 1, 4, Box.CAMPFIRE).start().run(4);
		float before = box.temp(4, 3, 4);
		assertTrue(before > 0);
		box.range = -1;
		box.grid.updateRanges();
		box.run(60);
		assertEquals(before, box.temp(4, 3, 4));
	}

	@Test
	void lavaLakeSettles() {
		Box box = new Box();
		box.skyFrom = 1;
		for (int x = -24; x <= 24; x++) {
			for (int z = -24; z <= 24; z++) {
				box.set(x, 0, z, Math.abs(x) < 16 && Math.abs(z) < 16 ? Box.LAVA : Box.STONE);
			}
		}

		box.start();
		for (int i = 0; i < 4; i++) {
			box.run(60);
			show("lake after minutes, sections, awake", i + 1, box.grid.sections().size(), box.grid.awakeCount());
		}

		// The rock below keeps warming for much longer, but the air has reached its steady turbulence.
		assertTrue(box.grid.awakeCount() < box.grid.sections().size() * 0.85);
		assertTrue(box.grid.sections().stream().filter(s -> s.y >= 2 && s.isAwake()).count() <= 4);
	}

	@Test
	void stepSpeed() {
		Box box = new Box();
		for (int x = -40; x <= 40; x++) {
			for (int z = -40; z <= 40; z++) {
				box.set(x, 0, z, Box.LAVA);
			}
		}

		box.start().run(20);
		int n = box.grid.awakeCount();
		long start = System.nanoTime();
		box.run(20);
		show("awake sections, microseconds per section step", n, (System.nanoTime() - start) / 1000F / 100 / n);
	}
}
