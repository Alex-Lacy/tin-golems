package io.github.alexlacy.tingolems.domain;

import io.github.alexlacy.tingolems.TinGolems;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * Dominion's land ownership, when Dominion is installed: a block's domain is the owner of the land it stands on. A golem
 * uses only chests on its dock's owner's land, and a retrieval block only chests on its own owner's land, so nobody's
 * network reaches into anyone else's chests. In the wilderness they work with nothing.
 *
 * <p>Dominion is found by name (its {@code DominionApi}, checked against the API version this was written for), so Tin
 * Golems needs nothing from it to build and behaves as before without it, in other dimensions, and wherever claim rules
 * don't apply.
 */
public final class Domain {
    private Domain() {}

    /** The Dominion API version this was written against. */
    static final int API_VERSION = 1;
    /** Where Dominion's API lives: today's package, then the one before Dominion's packages were renamed. */
    private static final String[] API_CLASSES = {"dominion.api.DominionApi", "io.github.alexlacy.dominion.api.DominionApi"};

    private record Api(MethodHandle rulesApply, MethodHandle ownerAt) {}

    private static volatile @Nullable Api api;
    private static volatile boolean looked;

    private static @Nullable Api api() {
        if (looked) return api;
        synchronized (Domain.class) {
            if (looked) return api;
            for (String name : API_CLASSES) {
                try {
                    Class<?> c = Class.forName(name);
                    int version = c.getField("VERSION").getInt(null);
                    if (version != API_VERSION) {
                        TinGolems.LOGGER.warn("Dominion API version {} (expected {}): golems and retrieval blocks ignore claims", version, API_VERSION);
                        break;
                    }
                    MethodHandles.Lookup l = MethodHandles.publicLookup();
                    api = new Api(l.findStatic(c, "rulesApply", MethodType.methodType(boolean.class, LevelAccessor.class)),
                            l.findStatic(c, "ownerAt", MethodType.methodType(Optional.class, LevelAccessor.class, BlockPos.class)));
                    TinGolems.LOGGER.info("Dominion found: golems and retrieval blocks keep to their owner's land");
                    break;
                } catch (ClassNotFoundException e) {
                    // not this name
                } catch (ReflectiveOperationException | RuntimeException e) {
                    TinGolems.LOGGER.warn("Dominion API not usable ({}): golems and retrieval blocks ignore claims", e.toString());
                    break;
                }
            }
            looked = true;
            return api;
        }
    }

    /** Whether Dominion is installed with an API this understands. */
    public static boolean present() {
        return api() != null;
    }

    /** Whether claim rules apply in this level (Dominion installed, a Dominion world's overworld, protection on). */
    public static boolean applies(LevelAccessor level) {
        Api a = api();
        if (a == null) return false;
        try {
            return (boolean) a.rulesApply.invoke(level);
        } catch (Throwable t) {
            return false;
        }
    }

    /** The owner of the land at pos; empty in the wilderness or where claim rules don't apply. */
    @SuppressWarnings("unchecked")
    public static Optional<UUID> owner(LevelAccessor level, BlockPos pos) {
        Api a = api();
        if (a == null) return Optional.empty();
        try {
            return (Optional<UUID>) a.ownerAt.invoke(level, pos);
        } catch (Throwable t) {
            return Optional.empty();
        }
    }

    /**
     * May a golem or retrieval block at {@code home} use the chest at {@code chest}? Yes where claim rules don't apply;
     * otherwise only if both stand on land of the same owner (never in the wilderness).
     */
    public static boolean sameDomain(LevelAccessor level, BlockPos home, BlockPos chest) {
        if (!applies(level)) return true;
        Optional<UUID> mine = owner(level, home);
        return mine.isPresent() && mine.equals(owner(level, chest));
    }
}
