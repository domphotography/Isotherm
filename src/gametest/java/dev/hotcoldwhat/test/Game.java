package dev.hotcoldwhat.test;

import dev.hotcoldwhat.client.ClientSettings;
import dev.hotcoldwhat.world.WorldHeat;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A flat test world at noon with handy shortcuts. The ground is at y = -61; the first air is y = -60. */
final class Game implements AutoCloseable {
	static final int Y = -60;
	final ClientGameTestContext context;
	TestSingleplayerContext world;

	Game(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.guiScale().set(3);
			client.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
			ClientSettings.overlay = false;
			ClientSettings.fahrenheit = false;
		});
		context.getInput().resizeWindow(1280, 720);
		this.world = context.worldBuilder().create();
		this.world.getConnection().waitForChunksRender();
		this.command("time set noon");
		this.command("gamerule send_command_feedback false");
		// Only the season tests want the climate to move.
		this.command("gamerule hotcoldwhat:seasons false");
	}

	static void log(String text) {
		System.out.println("[hcw] " + text);
	}

	static String f(double v) {
		return String.format(Locale.ROOT, "%.1f", v);
	}

	void command(String command, Object... args) {
		this.world.getServer().runCommand(command.formatted(args));
	}

	void ticks(int ticks) {
		this.context.waitTicks(ticks);
	}

	/**
	 * Lets the world run for a while without waiting for it: complete, ordinary server ticks, one right after another. The
	 * harness would otherwise hold the server to 20 ticks per second.
	 */
	void settle(double seconds) {
		this.settleExactly((int) (seconds * 20));
		this.ticks(4);
	}

	void settleExactly(int ticks) {
		for (int left = ticks; left > 0; left -= 100) {
			int batch = Math.min(left, 100);
			this.world.getServer().runOnServer(server -> {
				try {
					Method tick = MinecraftServer.class.getDeclaredMethod("tickServer", BooleanSupplier.class);
					tick.setAccessible(true);
					for (int i = 0; i < batch; i++) {
						tick.invoke(server, (BooleanSupplier) () -> true);
					}
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
			this.ticks(1);
		}
	}

	void seconds(double seconds) {
		this.ticks((int) (seconds * 20));
	}

	<T> T server(Function<ServerPlayer, T> action) {
		return this.world.getServer().computeOnServer(s -> action.apply(this.world.getConnection().getServerPlayer()));
	}

	<T> T heat(Function<WorldHeat, T> action) {
		return this.server(p -> action.apply(WorldHeat.of((ServerLevel) p.level())));
	}

	float temp(int x, int y, int z) {
		return this.heat(h -> h.temperature(new BlockPos(x, y, z)));
	}

	float layer(int x0, int x1, int y, int z0, int z1) {
		return this.heat(h -> {
			float sum = 0;
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					sum += h.temperature(new BlockPos(x, y, z));
				}
			}

			return sum / ((x1 - x0 + 1) * (z1 - z0 + 1));
		});
	}

	/** Puts the player somewhere, looking in a direction, and waits until the client has caught up. */
	void stand(double x, double y, double z, double yaw, double pitch) {
		this.command("tp @p %s %s %s %s %s", x, y, z, yaw, pitch);
		this.ticks(5);
		this.world.getConnection().waitForChunksRender();
	}

	void overlay(boolean on, int radius) {
		this.context.runOnClient(c -> {
			ClientSettings.overlay = on;
			ClientSettings.overlayRadius = radius;
		});
		this.ticks(25);
	}

	void shot(String name) {
		try {
			Path from = this.context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
			Path to = Path.of(System.getProperty("hotcoldwhat.shots"), name + ".png");
			Files.createDirectories(to.getParent());
			Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
			log("screenshot " + to);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	static void check(boolean ok, String what) {
		log((ok ? "ok: " : "FAILED: ") + what);
		if (!ok) {
			throw new AssertionError(what);
		}
	}

	/** Changes the climate around the origin (fillbiome accepts at most 32768 blocks at once). */
	void biome(String biome) {
		for (int x = -24; x < 24; x += 16) {
			for (int z = -24; z < 24; z += 16) {
				this.command("fillbiome %d %d %d %d %d %d %s", x, Y - 4, z, x + 15, Y + 27, z + 15, biome);
			}
		}

		this.settleExactly(100); // the mod remembers biomes for this long
		this.ticks(5);
	}

	/** Leaves the world and comes back. */
	void reopen() {
		TestWorldSave save = this.world.getWorldSave();
		this.world.close();
		this.world = save.open();
		this.world.getConnection().waitForChunksRender();
	}

	@Override
	public void close() {
		this.world.close();
	}
}
