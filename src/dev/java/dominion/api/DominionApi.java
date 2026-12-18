package dominion.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * A stand-in for Dominion's API, for development runs only (it is not in the jar). Dominion can't run inside Tin
 * Golems' game tests, since its rules only apply in a Dominion world, so this answers the two questions Tin Golems asks
 * from land the tests claim themselves. With no test claims standing, claim rules don't apply anywhere and everything
 * behaves as without Dominion.
 *
 * <p>The methods Tin Golems calls match Dominion's {@code DominionApi} version 1: {@link #rulesApply} and
 * {@link #ownerAt}. The {@code test*} methods are for the game tests.
 */
public final class DominionApi {
    private DominionApi() {}

    public static final int VERSION = 1;

    private record Claim(AABB box, UUID owner, long until) {}

    private static final Map<Object, List<Claim>> CLAIMS = new ConcurrentHashMap<>();

    private static long now(LevelAccessor level) {
        return level instanceof ServerLevel server ? server.getGameTime() : 0;
    }

    private static boolean overworld(LevelAccessor level) {
        return level instanceof ServerLevel server && server.dimension() == Level.OVERWORLD;
    }

    public static boolean rulesApply(LevelAccessor level) {
        if (!overworld(level)) return false;
        long now = now(level);
        for (List<Claim> claims : CLAIMS.values()) for (Claim c : claims) if (c.until() > now) return true;
        return false;
    }

    public static Optional<UUID> ownerAt(LevelAccessor level, BlockPos pos) {
        if (!overworld(level)) return Optional.empty();
        long now = now(level);
        for (List<Claim> claims : CLAIMS.values())
            for (Claim c : claims) if (c.until() > now && c.box().contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) return Optional.of(c.owner());
        return Optional.empty();
    }

    /**
     * Claims the blocks from {@code min} to {@code max} (inclusive, world positions) for {@code owner}, for one test.
     * The claim lapses by itself after {@code ticks}, so a failed test leaves nothing behind.
     */
    public static void testClaim(Object test, ServerLevel level, BlockPos min, BlockPos max, UUID owner, int ticks) {
        CLAIMS.computeIfAbsent(test, k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                .add(new Claim(AABB.encapsulatingFullBlocks(min, max), owner, level.getGameTime() + ticks));
    }

    /** Drops a test's claims. */
    public static void testRelease(Object test) {
        CLAIMS.remove(test);
    }
}
