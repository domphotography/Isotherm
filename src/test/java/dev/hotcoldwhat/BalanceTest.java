package dev.hotcoldwhat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BalanceTest {
	@Test
	void patterns() {
		assertTrue(Balance.matches("*copper*", "minecraft:waxed_copper_block"));
		assertTrue(Balance.matches("iron_*", "minecraft:iron_block"));
		assertFalse(Balance.matches("iron_*", "minecraft:raw_iron_block"));
		assertTrue(Balance.matches("*", "other:thing"));
		assertFalse(Balance.matches("minecraft:stone", "other:stone"));
		assertFalse(Balance.matches("*aa", "minecraft:a"));
	}

	@Test
	void colderFreezesFaster() {
		Balance.Cold cold = Balance.defaults().cold;
		assertEquals(0, cold.freezeRate(5));
		assertEquals(140F / (90 * 20), cold.freezeRate(-10), 1e-5);
		assertTrue(cold.freezeRate(-30) > cold.freezeRate(-10));
	}

	@Test
	void hotMetalBurnsMoreThanHotWood() {
		Balance.Burn burn = Balance.defaults().burn;
		assertEquals(0, burn.damage(40, 0.5F, 0));
		assertTrue(burn.damage(70, 0.5F, 0) >= 1);
		assertTrue(burn.damage(300, 0.5F, 0) > burn.damage(300, 0.004F, 0));
	}

	@Test
	void heatMakesThirsty() {
		Balance.Thirst thirst = Balance.defaults().thirst;
		assertEquals(20 / (25F * 1200), thirst.drain(15, false), 1e-6);
		assertTrue(thirst.drain(40, false) > 2 * thirst.drain(15, false));
	}

	@Test
	void userFileOverridesAndBadFileFallsBack(@TempDir Path dir) throws Exception {
		assertNull(Balance.reload(dir));
		Files.writeString(dir.resolve(Balance.FILE_NAME), "{ \"burn\": { \"hurtsFrom\": 99 } } // mine");
		assertNull(Balance.reload(dir));
		assertEquals(99, Balance.get().burn.hurtsFrom());
		assertEquals(10, Balance.get().burn.ticksBetween());
		Files.writeString(dir.resolve(Balance.FILE_NAME), "{ oops");
		assertNotNull(Balance.reload(dir));
		assertEquals(55, Balance.get().burn.hurtsFrom());
	}
}
