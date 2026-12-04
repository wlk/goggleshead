package dev.langiewicz.goggleshead.e2e;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Puts the player to bed at night on the integrated server, and wakes them up again on close.
 * In bed the game ignores the player's own rotation and points the camera along the bed, so this
 * exercises a different path through {@code Camera.alignWithEntity} than walking around.
 */
final class Bedtime implements AutoCloseable {

	private static final Direction BED_FACING = Direction.NORTH;
	/** In bed the game turns the camera from the head of the bed towards its foot. */
	static final float CAMERA_YAW_IN_BED = BED_FACING.toYRot() - 180;
	private static final String BED = "minecraft:red_bed[facing=" + BED_FACING.getSerializedName() + ",part=%s]";
	private static final String AIR = "minecraft:air";
	/** Beds only work at night: during the day the server wakes the player on the next tick. */
	private static final int MIDNIGHT = 18_000;
	private static final int MORNING = 1_000;
	/** Above 100 percent the night is never skipped, which would wake the player after 5 seconds. */
	private static final int NEVER_SKIP_NIGHT = 101;
	private static final int BED_DISTANCE = 2;

	private final GameDriver driver;
	private final GameDriver.World world;
	private final UUID sleeper;
	private final BlockPos foot;
	private final BlockPos head;

	private Bedtime(GameDriver driver, GameDriver.World world, UUID sleeper, BlockPos foot) {
		this.driver = driver;
		this.world = world;
		this.sleeper = sleeper;
		this.foot = foot;
		this.head = foot.relative(BED_FACING);
	}

	/**
	 * Places a bed next to the player, sets the time to midnight and lies the player down in it. If
	 * lying down fails, the bed, the time and the game rule are put back before the failure is rethrown.
	 */
	static Bedtime goToBed(GameDriver driver, GameDriver.World world) {
		Bedtime bedtime = driver.computeOnClient(minecraft -> new Bedtime(driver, world,
				minecraft.player.getUUID(), minecraft.player.blockPosition().east(BED_DISTANCE)));
		try {
			bedtime.lieDown();
		} catch (RuntimeException | AssertionError failure) {
			bedtime.closeAfter(failure);
			throw failure;
		}
		return bedtime;
	}

	/** Cleans up after a failed {@link #lieDown}, keeping that failure as the one reported. */
	private void closeAfter(Throwable failure) {
		try {
			close();
		} catch (RuntimeException | AssertionError cleanup) {
			failure.addSuppressed(cleanup);
		}
	}

	private void lieDown() {
		world.runOnServer(server -> {
			server.getGameRules().set(GameRules.PLAYERS_SLEEPING_PERCENTAGE, NEVER_SKIP_NIGHT, server);
			command(server, "time set " + MIDNIGHT);
			command(server, setBlock(foot, BED.formatted("foot")));
			command(server, setBlock(head, BED.formatted("head")));
			if (!sleeper(server).startSleeping(head)) {
				throw new AssertionError("the player could not lie down in the bed at " + head);
			}
		});
		driver.waitFor(minecraft -> minecraft.player.isSleeping());
	}

	/** Fails if the server woke the player up, which would make the camera checks meaningless. */
	void expectAsleep() {
		if (!driver.computeOnClient(minecraft -> minecraft.player.isSleeping())) {
			throw new AssertionError("the player woke up during the in-bed check");
		}
	}

	@Override
	public void close() {
		world.runOnServer(server -> {
			sleeper(server).stopSleepInBed(true, true);
			command(server, setBlock(head, AIR));
			command(server, setBlock(foot, AIR));
			command(server, "time set " + MORNING);
			int defaultPercentage = MinecraftServer.DEFAULT_GAME_RULES.get().get(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
			server.getGameRules().set(GameRules.PLAYERS_SLEEPING_PERCENTAGE, defaultPercentage, server);
		});
		// Waking up closes the in-bed chat screen; later checks press keys, so no screen may stay open.
		driver.waitFor(minecraft -> !minecraft.player.isSleeping() && minecraft.gui.screen() == null);
	}

	private ServerPlayer sleeper(MinecraftServer server) {
		return server.getPlayerList().getPlayer(sleeper);
	}

	private static void command(MinecraftServer server, String command) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
	}

	private static String setBlock(BlockPos pos, String block) {
		return "setblock %d %d %d %s".formatted(pos.getX(), pos.getY(), pos.getZ(), block);
	}
}
