package tingolems.domain;

import tingolems.TinGolems;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * Dominion's land ownership, when Dominion is installed: a block's domain is the owner of the land it stands on. A golem
 * uses only chests on its dock's owner's land, and a retrieval block only chests on its own owner's land, so nobody's
 * network reaches into anyone else's chests. In the wilderness they work with nothing.
 *
 * <p>Dominion is found by name (its {@code DominionApi}), so Tin Golems needs nothing from it to build and behaves as
 * before without it, in other dimensions, and wherever claims aren't live.
 *
 * <p>A Dominion from before Dec 19 2026 said claim rules apply in every overworld, also in a world that isn't a Dominion
 * world, where everything then counted as wilderness and nothing here worked. Such a build is known by its API lacking
 * {@code mayUse} (both arrived together), and for it this also asks Dominion whether the world is a Dominion world.
 *
 * <p>This guards other players' storage, so it fails closed: if Dominion is installed but its API is a version this
 * was not written for, or a call into it fails, golems and retrieval blocks use nothing in the overworld until the two
 * mods match again. Opening every network on the server would be the worse mistake.
 */
public final class Domain {
    private Domain() {}

    /** The Dominion API version this was written against. Dominion adds methods without changing it. */
    static final int API_VERSION = 1;
    /** Where Dominion's API lives. */
    private static final String[] DOMINION = {"dominion.api.DominionApi"};
    private static volatile String[] API_CLASSES = DOMINION;
    /** Dominion's own class that knows whether this world is a Dominion world. Only an old Dominion is asked this way. */
    private static final String SESSION = "dominion.claims.Claims";
    private static volatile String SESSION_CLASS = SESSION;

    /**
     * Dominion's answers. The first two are in every version 1; the others are looked up by name and used when there:
     * {@code mayUse} (may this player use this block, added after version 1 first shipped) and {@code mayBreak} (may
     * this player break this block). {@code session} is only there for a Dominion without {@code mayUse}: its
     * {@code rulesApply} is true in any overworld, and this gives the world's Dominion session, null in other worlds.
     */
    private record Api(MethodHandle rulesApply, MethodHandle ownerAt, @Nullable MethodHandle mayUse, @Nullable MethodHandle mayBreak,
                       @Nullable MethodHandle session) {}

    private static volatile @Nullable Api api;
    /** Dominion is installed but can't be asked: nothing is used in the overworld. */
    private static volatile boolean unusable;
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
                        unusable = true;
                        TinGolems.LOGGER.error("Dominion API version {} (this Tin Golems knows {}): golems and retrieval blocks use no chests in the "
                                + "overworld until Tin Golems is updated", version, API_VERSION);
                        break;
                    }
                    MethodHandles.Lookup l = MethodHandles.publicLookup();
                    MethodHandle mayUse = optional(l, c, "mayUse", MethodType.methodType(boolean.class, LevelAccessor.class, BlockPos.class, Player.class));
                    api = new Api(l.findStatic(c, "rulesApply", MethodType.methodType(boolean.class, LevelAccessor.class)),
                            l.findStatic(c, "ownerAt", MethodType.methodType(Optional.class, LevelAccessor.class, BlockPos.class)),
                            mayUse,
                            optional(l, c, "mayBreak", MethodType.methodType(boolean.class, LevelAccessor.class, BlockPos.class, UUID.class)),
                            mayUse == null ? session(l, c) : null);
                    TinGolems.LOGGER.info("Dominion found: golems and retrieval blocks keep to their owner's land");
                    break;
                } catch (ClassNotFoundException e) {
                    // not this name
                } catch (ReflectiveOperationException | RuntimeException e) {
                    unusable = true;
                    TinGolems.LOGGER.error("Dominion API not usable ({}): golems and retrieval blocks use no chests in the overworld", e.toString());
                    break;
                }
            }
            looked = true;
            return api;
        }
    }

    private static @Nullable MethodHandle optional(MethodHandles.Lookup lookup, Class<?> c, String name, MethodType type) {
        try {
            return lookup.findStatic(c, name, type);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** How to ask an old Dominion for the world's session, or null if this build has no such thing (then nothing changes). */
    private static @Nullable MethodHandle session(MethodHandles.Lookup lookup, Class<?> apiClass) {
        try {
            return lookup.unreflect(Class.forName(SESSION_CLASS, true, apiClass.getClassLoader()).getMethod("session"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A call into Dominion failed. From here on nothing is used in the overworld, and the log says why once. */
    private static void failed(Throwable t) {
        if (!unusable) TinGolems.LOGGER.error("A call into Dominion failed: golems and retrieval blocks use no chests in the overworld", t);
        unusable = true;
    }

    private static boolean overworld(LevelAccessor level) {
        return level instanceof Level l && l.dimension() == Level.OVERWORLD;
    }

    /** Whether Dominion is installed with an API this understands. */
    public static boolean present() {
        return api() != null && !unusable;
    }

    /** Whether claims are live in this level (Dominion installed, a Dominion world's overworld, protection on). */
    public static boolean applies(LevelAccessor level) {
        Api a = api();
        if (unusable) return overworld(level);
        if (a == null) return false;
        boolean rules;
        try {
            rules = (boolean) a.rulesApply.invoke(level);
        } catch (Throwable t) {
            failed(t);
            return overworld(level);
        }
        if (!rules || a.session == null) return rules;
        try {
            return (Object) a.session.invoke() != null;
        } catch (Throwable t) {
            return true; // can't tell: keep Dominion's own answer, which is the careful one
        }
    }

    /** The owner of the land at pos; empty in the wilderness or where claims aren't live. */
    @SuppressWarnings("unchecked")
    public static Optional<UUID> owner(LevelAccessor level, BlockPos pos) {
        Api a = api();
        if (a == null || unusable) return Optional.empty();
        try {
            return (Optional<UUID>) a.ownerAt.invoke(level, pos);
        } catch (Throwable t) {
            failed(t);
            return Optional.empty();
        }
    }

    /**
     * May a golem or retrieval block at {@code home} use the chest at {@code chest}? Yes where claims aren't live;
     * otherwise only if both stand on land of the same owner (never in the wilderness).
     */
    public static boolean sameDomain(LevelAccessor level, BlockPos home, BlockPos chest) {
        if (!applies(level)) return true;
        Optional<UUID> mine = owner(level, home);
        return mine.isPresent() && mine.equals(owner(level, chest));
    }

    /**
     * Whether two spots are on the same land: the same owner's, or both in the wilderness. A golem keeps its feet on
     * the land its dock stands on, where its owner's protection covers it and what it carries.
     */
    public static boolean sameLand(LevelAccessor level, BlockPos a, BlockPos b) {
        return !applies(level) || owner(level, a).equals(owner(level, b));
    }

    /**
     * May this player use the block at pos (label a chest, take from a retrieval block, take a golem's cargo)? Dominion's
     * own answer where it gives one. An older Dominion can't be asked, and then this says yes: its own rule for
     * right-clicks, which runs before ours, is what refuses strangers.
     */
    public static boolean mayUse(LevelAccessor level, BlockPos pos, Player player) {
        Api a = api();
        if (unusable) return !overworld(level);
        if (a == null || a.mayUse == null || !applies(level)) return true;
        try {
            return (boolean) a.mayUse.invoke(level, pos, player);
        } catch (Throwable t) {
            failed(t);
            return false;
        }
    }

    /**
     * May this player knock loose a golem whose dock is at pos? On claimed land only its owner and their allies (and
     * an operator in creative mode); anywhere else, anyone, as without Dominion.
     */
    public static boolean mayBreak(LevelAccessor level, BlockPos pos, Player player) {
        Api a = api();
        if (unusable) return !overworld(level) || player.canUseGameMasterBlocks();
        if (a == null || a.mayBreak == null || !applies(level) || player.canUseGameMasterBlocks()) return true;
        if (owner(level, pos).isEmpty()) return true;
        try {
            return (boolean) a.mayBreak.invoke(level, pos, player.getUUID());
        } catch (Throwable t) {
            failed(t);
            return false;
        }
    }

    /**
     * For tests: look for Dominion's API under another class name, or under its real one again with {@code null}, as
     * if for the first time.
     */
    public static void lookFor(@Nullable String className) {
        lookFor(className, null);
    }

    /** For tests: the same, with another class standing in for the one an old Dominion keeps its session in. */
    public static void lookFor(@Nullable String className, @Nullable String sessionClassName) {
        synchronized (Domain.class) {
            API_CLASSES = className == null ? DOMINION : new String[] {className};
            SESSION_CLASS = sessionClassName == null ? SESSION : sessionClassName;
            api = null;
            unusable = false;
            looked = false;
        }
    }
}
