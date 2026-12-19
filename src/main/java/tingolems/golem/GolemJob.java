package tingolems.golem;

import tingolems.Config;
import tingolems.Content;
import tingolems.chest.ChestIndex;
import tingolems.domain.Domain;
import tingolems.chest.TinChestBlock;
import tingolems.chest.TinChestBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a switched-on tin golem does. It works inside a box around its home dock and knows every tin chest in that box
 * from the {@link ChestIndex}, so it never wanders looking for chests.
 *
 * <p>Sorting: it picks the nearest unlabeled chest that holds something a labeled chest has room for, takes up to its
 * carrying limit of such stacks (nothing else is touched), and then visits the labeled chests in the shortest order
 * ({@link Routes}). Anything it ends up unable to deliver, because a chest filled up or lost its label on the way, goes
 * back into an unlabeled chest.
 *
 * <p>Walking: for a chest it works out every spot it could stand to reach it, a chest up to two blocks above its feet
 * included, and asks for one path to whichever spot is nearest by foot. A chest it cannot get to is left alone for a
 * couple of minutes.
 *
 * <p>With nothing to sort it strolls about its area and peeks into chests. When the dock loses its signal it walks
 * home and switches off there; if it cannot get home it switches off where it stands.
 */
final class GolemJob {
    private enum Phase { IDLE, TO_SOURCE, AT_SOURCE, TO_DEST, AT_DEST, TO_PEEK, AT_PEEK, STROLL, PAUSE, GO_HOME }

    /** One stack to take from the source chest. */
    private record Pick(int slot, ItemStack like, int amount) {}

    private static final int UNREACHABLE_TICKS = 2400, NO_PROGRESS_TICKS = 100, MAX_REPATHS = 4, QUEUE_TICKS = 1200, CLAIM_TICKS = 1200,
            HOME_TICKS = 900, RESCAN_TICKS = 200, SOUND_TICK = 9, PEEK_TICKS = 60, PROUD_STACKS = 3, PROUD_GAP_TICKS = 600, NUDGE_TICKS = 30;

    private final TinGolem golem;
    private Phase phase = Phase.IDLE;
    private int ticks;
    private @Nullable BlockPos target;
    private Set<BlockPos> stands = Set.of();
    private List<Pick> picks = List.of();
    private boolean returning, works;
    private int pause;
    /** Stacks picked up since the golem last ran out of work, and when it last celebrated. */
    private int runStacks;
    private long lastProud = -PROUD_GAP_TICKS;

    private long nextScan, lastFullScan, seenVersion = -1;
    private final Map<BlockPos, Long> unreachable = new HashMap<>();
    /** Walking: the fewest path steps left so far on this leg, and how far off the chest was when the leg began. */
    private int fewestLeft;
    private double legStart;
    private int sinceProgress, repaths, waited, nudges;

    GolemJob(TinGolem golem) {
        this.golem = golem;
    }

    /** What the golem is up to, for test failures and log messages. */
    String describe() {
        return phase + " target " + target + " stands " + stands.size() + " repaths " + repaths + " nudges " + nudges + " unreachable " + unreachable.keySet()
                + " at " + golem.position() + " in " + golem.level().getBlockState(golem.blockPosition()).getBlock() + " on "
                + golem.level().getBlockState(golem.blockPosition().below()).getBlock() + " home " + golem.home()
                + " nav " + (golem.getNavigation().isDone() ? "done" : "going");
    }

    /** Forgets what it was doing; used when the golem wakes or has its cargo taken. */
    void reset() {
        release();
        golem.closeChest();
        phase = Phase.IDLE;
        ticks = 0;
        target = null;
        picks = List.of();
        seenVersion = -1;
        nextScan = 0;
    }

    /** Hit while busy at a chest: it lets go and starts over. */
    void interrupted() {
        if (phase == Phase.AT_SOURCE || phase == Phase.AT_DEST || phase == Phase.AT_PEEK) begin(Phase.IDLE);
    }

    void tick(ServerLevel level) {
        ticks++;
        if (golem.mode() == TinGolem.Mode.PROUD) return;
        TinGolem.Dock dock = golem.dock();
        if (dock == TinGolem.Dock.NONE) {
            release();
            golem.loseHome();
            return;
        }
        if (dock == TinGolem.Dock.UNPOWERED && phase != Phase.GO_HOME) begin(Phase.GO_HOME);
        else if (dock == TinGolem.Dock.POWERED && phase == Phase.GO_HOME) begin(Phase.IDLE);

        switch (phase) {
            case IDLE -> idle(level);
            case TO_SOURCE, TO_DEST, TO_PEEK -> walk(level);
            case AT_SOURCE -> atSource(level);
            case AT_DEST -> atDest(level);
            case AT_PEEK -> atPeek(level);
            case STROLL -> {
                if (findWork(level)) return;
                if (golem.getNavigation().isDone() || ticks > 200) pause(20 + golem.getRandom().nextInt(40));
            }
            case PAUSE -> {
                if (findWork(level)) return;
                if (ticks > pause) begin(Phase.IDLE);
            }
            case GO_HOME -> goHome(level);
        }
    }

    private void begin(Phase next) {
        golem.closeChest();
        if (phase == Phase.TO_SOURCE || phase == Phase.AT_SOURCE) release();
        phase = next;
        ticks = 0;
        waited = 0;
        repaths = 0;
        nudges = 0;
        sinceProgress = 0;
        fewestLeft = Integer.MAX_VALUE;
        legStart = Double.MAX_VALUE;
        if (next == Phase.IDLE || next == Phase.GO_HOME || next == Phase.STROLL || next == Phase.PAUSE) {
            golem.setMode(TinGolem.Mode.IDLE);
            if (next != Phase.STROLL) golem.getNavigation().stop();
        }
        if (next == Phase.IDLE) {
            target = null;
            picks = List.of();
        }
    }

    private void pause(int forTicks) {
        begin(Phase.PAUSE);
        pause = forTicks;
    }

    private void release() {
        if (target != null && golem.level() instanceof ServerLevel level) ChestIndex.of(level).release(target, golem.getUUID());
    }

    // ----- deciding what to do -----

    private void idle(ServerLevel level) {
        if (golem.hasCargo()) {
            if (!planDelivery(level)) pause(60); // nowhere to put it yet: hold on to it and look again shortly
            return;
        }
        nextScan = 0;
        if (findWork(level)) return;
        if (runStacks > 0) {
            // The drop-off chests are dealt with. A real job done earns a moment of pride, but not every odd item.
            boolean proud = runStacks >= PROUD_STACKS && level.getGameTime() - lastProud > PROUD_GAP_TICKS;
            runStacks = 0;
            if (proud) {
                lastProud = level.getGameTime();
                pause(TinGolem.PROUD_TICKS + 10);
                golem.celebrate();
                return;
            }
        }
        int roll = golem.getRandom().nextInt(10);
        if (roll < 4 && planPeek(level)) return;
        if (roll < 8 && stroll()) return;
        pause(30 + golem.getRandom().nextInt(30));
    }

    /** Looks for something to sort, at most once a second and only when a chest has changed (or every ten seconds anyway). */
    private boolean findWork(ServerLevel level) {
        if (golem.hasCargo()) return false;
        long now = level.getGameTime();
        if (now < nextScan) return false;
        nextScan = now + 20;
        long version = ChestIndex.of(level).version();
        if (version == seenVersion && now - lastFullScan < RESCAN_TICKS) return false;
        seenVersion = version;
        lastFullScan = now;
        return planPickup(level);
    }

    /** A chest as the golem sees it: a pair counts once, under the lower of its two positions. */
    private record Spot(BlockPos pos, @Nullable BlockPos partner, TinChestBlockEntity chest, Container storage, ItemStack label) {
        boolean labeled() {
            return !label.isEmpty();
        }

        boolean accepts(ItemStack stack) {
            return !label.isEmpty() && ItemStack.isSameItem(label, stack);
        }
    }

    /**
     * The chest at pos as the golem sees it, or null if it can't use it. With Dominion, only chests on the land of its
     * dock's owner: checked when planning a round and again at every chest, so a cell lost mid-round stops at once.
     */
    private @Nullable Spot spot(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof TinChestBlockEntity chest)) return null;
        BlockPos home = golem.home();
        if (home == null || !Domain.sameDomain(level, home, pos)) return null;
        BlockState state = chest.getBlockState();
        if (!(state.getBlock() instanceof TinChestBlock)) return null;
        BlockPos partner = TinChestBlock.partner(state, pos);
        if (partner != null && !(level.isLoaded(partner) && level.getBlockEntity(partner) instanceof TinChestBlockEntity)) partner = null;
        if (partner != null && !Domain.sameDomain(level, home, partner)) return null; // a pair astride a border
        Container storage = TinChestBlock.storage(level, pos);
        if (storage == null) return null;
        BlockPos key = partner != null && partner.compareTo(pos) < 0 ? partner : pos;
        BlockPos other = partner == null ? null : (key.equals(pos) ? partner : pos);
        return new Spot(key, other, chest, storage, chest.label());
    }

    /** Every chest in the work area the golem could use right now. */
    private List<Spot> spots(ServerLevel level) {
        BlockPos home = golem.home();
        if (home == null) return List.of();
        long now = level.getGameTime();
        unreachable.values().removeIf(until -> until < now);
        List<Spot> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (TinChestBlockEntity chest : ChestIndex.of(level).inBox(home, Config.GOLEM_RADIUS.get(), Config.GOLEM_HEIGHT.get())) {
            Spot spot = spot(level, chest.getBlockPos());
            if (spot == null || !seen.add(spot.pos) || unreachable.containsKey(spot.pos)) continue;
            if (!level.isPositionEntityTicking(spot.pos) || blocked(level, spot)) continue;
            out.add(spot);
        }
        return out;
    }

    private static boolean blocked(ServerLevel level, Spot spot) {
        return ChestBlock.isChestBlockedAt(level, spot.pos) || spot.partner != null && ChestBlock.isChestBlockedAt(level, spot.partner);
    }

    private static boolean inUse(Spot spot) {
        return !spot.storage.getEntitiesWithContainerOpen().isEmpty();
    }

    private double distance(Spot spot) {
        return Math.sqrt(spot.pos.distToCenterSqr(golem.position()));
    }

    /** How many more of a stack fit in a container. */
    static int room(Container container, ItemStack stack) {
        int room = 0, max = Math.min(stack.getMaxStackSize(), container.getMaxStackSize());
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack there = container.getItem(slot);
            if (there.isEmpty()) room += max;
            else if (ItemStack.isSameItemSameComponents(there, stack)) room += Math.max(0, max - there.getCount());
        }
        return room;
    }

    /** Puts as much of a stack as fits into a container, topping up matching stacks first. Shrinks the stack. */
    static void insert(Container container, ItemStack stack) {
        int max = Math.min(stack.getMaxStackSize(), container.getMaxStackSize());
        for (int slot = 0; slot < container.getContainerSize() && !stack.isEmpty(); slot++) {
            ItemStack there = container.getItem(slot);
            if (!there.isEmpty() && ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < max) {
                int moved = Math.min(stack.getCount(), max - there.getCount());
                there.grow(moved);
                stack.shrink(moved);
            }
        }
        for (int slot = 0; slot < container.getContainerSize() && !stack.isEmpty(); slot++) {
            if (container.getItem(slot).isEmpty()) container.setItem(slot, stack.split(Math.min(stack.getCount(), max)));
        }
        container.setChanged();
    }

    /** Chooses a drop-off chest to empty and what to take from it. */
    private boolean planPickup(ServerLevel level) {
        List<Spot> spots = spots(level);
        Map<Item, List<Spot>> labeled = new HashMap<>();
        List<Spot> sources = new ArrayList<>();
        for (Spot spot : spots) {
            if (spot.labeled()) labeled.computeIfAbsent(spot.label.getItem(), k -> new ArrayList<>()).add(spot);
            else sources.add(spot);
        }
        if (labeled.isEmpty() || sources.isEmpty()) return false;
        // Nearest first, but a chest someone has open goes to the back: they are probably still filling it.
        sources.sort(Comparator.<Spot>comparingInt(s -> inUse(s) ? 1 : 0).thenComparingDouble(this::distance));
        ChestIndex index = ChestIndex.of(level);
        long now = level.getGameTime();
        int capacity = Config.GOLEM_STACKS.get();
        for (Spot source : sources) {
            if (index.claimedByOther(source.pos, golem.getUUID(), now)) continue;
            List<Pick> chosen = choose(source, labeled, capacity);
            if (chosen.isEmpty()) continue;
            if (!head(level, source, Phase.TO_SOURCE)) continue;
            index.claim(source.pos, golem.getUUID(), now + CLAIM_TICKS);
            picks = chosen;
            return true;
        }
        return false;
    }

    /** The stacks in a drop-off chest that have somewhere to go, up to the carrying limit. */
    private List<Pick> choose(Spot source, Map<Item, List<Spot>> labeled, int capacity) {
        List<Pick> out = new ArrayList<>();
        for (int slot = 0; slot < source.storage.getContainerSize() && out.size() < capacity; slot++) {
            ItemStack stack = source.storage.getItem(slot);
            if (stack.isEmpty()) continue;
            List<Spot> homes = labeled.get(stack.getItem());
            if (homes == null) continue;
            int room = 0;
            for (Spot home : homes) room += room(home.storage, stack);
            for (Pick pick : out) if (ItemStack.isSameItemSameComponents(pick.like, stack)) room -= pick.amount;
            int amount = Math.min(stack.getCount(), room);
            if (amount > 0) out.add(new Pick(slot, stack.copyWithCount(1), amount));
        }
        return out;
    }

    /** Chooses where to take what is being carried: the first stop of the shortest round, or failing that a drop-off chest. */
    private boolean planDelivery(ServerLevel level) {
        List<Spot> spots = spots(level);
        List<ItemStack> cargo = golem.cargo();
        // For each carried stack, the nearest labeled chest with room for it.
        List<Spot> stops = new ArrayList<>();
        for (ItemStack stack : cargo) {
            Spot nearest = null;
            for (Spot spot : spots)
                if (spot.accepts(stack) && room(spot.storage, stack) > 0 && (nearest == null || distance(spot) < distance(nearest))) nearest = spot;
            if (nearest != null && !stops.contains(nearest)) stops.add(nearest);
        }
        if (!stops.isEmpty()) {
            List<Routes.Point> points = new ArrayList<>();
            for (Spot stop : stops) points.add(new Routes.Point(stop.pos.getX() + 0.5, stop.pos.getY() + 0.5, stop.pos.getZ() + 0.5));
            int[] order = Routes.shortest(new Routes.Point(golem.getX(), golem.getY(), golem.getZ()), points);
            for (int i : order) {
                Spot stop = stops.get(i);
                if (head(level, stop, Phase.TO_DEST)) {
                    returning = false;
                    golem.bringToHand(stop::accepts);
                    return true;
                }
            }
        }
        // Nothing carried has a labeled chest to go to: put it back in a drop-off chest.
        Spot back = null;
        for (Spot spot : spots) {
            if (spot.labeled()) continue;
            boolean fits = false;
            for (ItemStack stack : cargo) if (room(spot.storage, stack) > 0) fits = true;
            if (fits && (back == null || distance(spot) < distance(back))) back = spot;
        }
        if (back != null && head(level, back, Phase.TO_DEST)) {
            returning = true;
            return true;
        }
        return false;
    }

    private boolean planPeek(ServerLevel level) {
        List<Spot> spots = spots(level);
        if (spots.isEmpty()) return false;
        Spot spot = spots.get(golem.getRandom().nextInt(spots.size()));
        return !inUse(spot) && head(level, spot, Phase.TO_PEEK);
    }

    private boolean stroll() {
        BlockPos home = golem.home();
        Vec3 to = DefaultRandomPos.getPos(golem, 8, 4);
        if (to == null || home == null) return false;
        int radius = Config.GOLEM_RADIUS.get(), height = Config.GOLEM_HEIGHT.get();
        if (Math.abs(to.x - home.getX()) > radius || Math.abs(to.z - home.getZ()) > radius || Math.abs(to.y - home.getY()) > height) {
            to = DefaultRandomPos.getPosTowards(golem, 8, 4, Vec3.atBottomCenterOf(home), Math.PI / 2);
            if (to == null) return false;
        }
        if (!golem.onOwnLand(BlockPos.containing(to))) return false;
        begin(Phase.STROLL);
        return golem.getNavigation().moveTo(to.x, to.y, to.z, 0.8);
    }

    // ----- walking to a chest -----

    /** Sets off for a chest. False if there is nowhere to stand by it or no way there. */
    private boolean head(ServerLevel level, Spot spot, Phase next) {
        Set<BlockPos> spots = standsFor(level, spot);
        if (spots.isEmpty()) {
            unreachable.put(spot.pos, level.getGameTime() + UNREACHABLE_TICKS);
            return false;
        }
        if (!spots.contains(golem.blockPosition())) {
            Path path = golem.getNavigation().createPath(spots, 0);
            if (path == null) {
                unreachable.put(spot.pos, level.getGameTime() + UNREACHABLE_TICKS);
                return false;
            }
            begin(next);
            golem.getNavigation().moveTo(path, 1.0);
        } else {
            begin(next);
        }
        target = spot.pos;
        stands = spots;
        legStart = distance(spot);
        return true;
    }

    /**
     * Where the golem can stand to reach a chest: beside it on any side, with its feet level with the chest, one or two
     * blocks below it, or one above. The space between the golem and the chest has to be open.
     */
    private Set<BlockPos> standsFor(ServerLevel level, Spot spot) {
        Set<BlockPos> out = new HashSet<>();
        for (BlockPos chest : spot.partner == null ? List.of(spot.pos) : List.of(spot.pos, spot.partner)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos beside = chest.relative(side);
                if (beside.equals(spot.pos) || beside.equals(spot.partner)) continue;
                for (int down = -1; down <= 2; down++) {
                    BlockPos feet = beside.below(down);
                    boolean open = true;
                    for (int y = feet.getY() + 1; y <= chest.getY() && open; y++) open = open(level, beside.atY(y));
                    if (open && canStand(feet)) out.add(feet.immutable());
                }
            }
        }
        return out;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Whether the golem can stand here. It keeps off the tops of chests, although it could hop up on them, and off
     * land that isn't its dock's.
     */
    private boolean canStand(BlockPos feet) {
        if (TinGolem.isChest(golem.level().getBlockState(feet.below())) || !golem.onOwnLand(feet)) return false;
        PathType type = WalkNodeEvaluator.getPathTypeStatic(golem, feet);
        return type == PathType.WALKABLE || type == PathType.WALKABLE_DOOR || type == PathType.DOOR_OPEN;
    }

    private void walk(ServerLevel level) {
        Spot spot = target == null ? null : spot(level, target);
        boolean stillWanted = spot != null && !blocked(level, spot) && switch (phase) {
            case TO_SOURCE -> !spot.labeled();
            case TO_DEST -> returning ? !spot.labeled() : spot.labeled();
            default -> true;
        };
        if (!stillWanted) {
            begin(Phase.IDLE);
            return;
        }
        if (phase == Phase.TO_PEEK && findWork(level)) return;
        double distance = distance(spot);
        boolean arrived = stands.contains(golem.blockPosition()) && golem.onGround();
        if (inUse(spot) && (arrived || distance < 3.0)) {
            // Someone is at this chest: wait a few steps off until they are done, as copper golems do.
            golem.getNavigation().stop();
            golem.getLookControl().setLookAt(Vec3.atCenterOf(spot.pos));
            if (phase == Phase.TO_PEEK || ++waited > QUEUE_TICKS) begin(Phase.IDLE);
            return;
        }
        if (arrived) {
            golem.getNavigation().stop();
            arrive(level, spot);
            return;
        }
        // Progress is steps of the path used up, so a long way round a wall still counts as getting there.
        Path current = golem.getNavigation().getPath();
        int left = current == null ? Integer.MAX_VALUE : current.getNodeCount() - current.getNextNodeIndex();
        if (left < fewestLeft) {
            fewestLeft = left;
            sinceProgress = 0;
        } else if (++sinceProgress > NO_PROGRESS_TICKS) {
            golem.getNavigation().stop();
        }
        if (golem.getNavigation().isDone()) {
            // A path counts as walked a little short of its last step, which can leave the golem on the edge of the
            // next block over. From there it simply steps onto the spot.
            BlockPos near = nearestStand();
            if (near != null && nudges++ < NUDGE_TICKS) {
                golem.getMoveControl().setWantedPosition(near.getX() + 0.5, near.getY(), near.getZ() + 0.5, 1.0);
                return;
            }
            nudges = 0;
            // A leg that ended clearly nearer the chest was a good one (a long trip is walked in several); only
            // legs that got nowhere count against the chest.
            if (distance < legStart - 2.0) repaths = 0;
            legStart = distance;
            fewestLeft = Integer.MAX_VALUE;
            sinceProgress = 0;
            Path path = repaths++ < MAX_REPATHS ? golem.getNavigation().createPath(stands, 0) : null;
            if (path == null) giveUp(level, spot);
            else golem.getNavigation().moveTo(path, 1.0);
        }
    }

    /** A standing spot within a step of the golem, on its own level. */
    private @Nullable BlockPos nearestStand() {
        BlockPos best = null;
        double bestDistance = 1.5 * 1.5;
        for (BlockPos stand : stands) {
            if (Math.abs(stand.getY() - golem.getY()) > 0.6) continue;
            double dx = stand.getX() + 0.5 - golem.getX(), dz = stand.getZ() + 0.5 - golem.getZ();
            double d = dx * dx + dz * dz;
            if (d < bestDistance) {
                bestDistance = d;
                best = stand;
            }
        }
        return best;
    }

    private void giveUp(ServerLevel level, Spot spot) {
        unreachable.put(spot.pos, level.getGameTime() + UNREACHABLE_TICKS);
        begin(Phase.IDLE);
    }

    private void arrive(ServerLevel level, Spot spot) {
        Phase at = switch (phase) {
            case TO_SOURCE -> Phase.AT_SOURCE;
            case TO_DEST -> Phase.AT_DEST;
            default -> Phase.AT_PEEK;
        };
        phase = at; // not begin(): the claim on a source chest is kept while the golem empties it
        ticks = 0;
        works = switch (at) {
            case AT_SOURCE -> anyPickLeft(spot);
            case AT_DEST -> anyFits(level, spot);
            default -> false;
        };
        spot.storage.startOpen(golem);
        golem.setOpenedChestPos(spot.chest.getBlockPos());
        golem.setMode(switch (at) {
            case AT_SOURCE -> works ? TinGolem.Mode.GETTING_ITEM : TinGolem.Mode.GETTING_NO_ITEM;
            case AT_DEST -> works ? TinGolem.Mode.DROPPING_ITEM : TinGolem.Mode.DROPPING_NO_ITEM;
            default -> TinGolem.Mode.GETTING_NO_ITEM;
        });
    }

    // ----- at a chest -----

    /** Common to every visit: stand still, look at the chest, make the sound. Returns the chest, or null if it has gone. */
    private @Nullable Spot attend(ServerLevel level) {
        Spot spot = target == null ? null : spot(level, target);
        if (spot == null) {
            begin(Phase.IDLE);
            return null;
        }
        golem.getNavigation().stop();
        golem.setDeltaMovement(0, golem.getDeltaMovement().y, 0);
        golem.getLookControl().setLookAt(Vec3.atCenterOf(golem.openedChestPos() != null ? golem.openedChestPos() : spot.pos));
        if (ticks == SOUND_TICK) {
            golem.playSound(switch (golem.mode()) {
                case GETTING_ITEM -> Content.GOLEM_ITEM_GET.get();
                case DROPPING_ITEM -> Content.GOLEM_ITEM_DROP.get();
                case DROPPING_NO_ITEM -> Content.GOLEM_ITEM_NO_DROP.get();
                default -> Content.GOLEM_ITEM_NO_GET.get();
            }, 1.0F, 1.0F);
        }
        return spot;
    }

    private boolean anyPickLeft(Spot spot) {
        for (Pick pick : picks) if (find(spot.storage, pick) >= 0) return true;
        return false;
    }

    /** The slot a pick is in now: where it was planned, or wherever the same item has moved to. */
    private static int find(Container storage, Pick pick) {
        if (pick.slot < storage.getContainerSize() && ItemStack.isSameItemSameComponents(storage.getItem(pick.slot), pick.like)) return pick.slot;
        for (int slot = 0; slot < storage.getContainerSize(); slot++)
            if (ItemStack.isSameItemSameComponents(storage.getItem(slot), pick.like)) return slot;
        return -1;
    }

    private void atSource(ServerLevel level) {
        Spot spot = attend(level);
        if (spot == null) return;
        if (ticks < Config.GOLEM_CHEST_TICKS.get()) return;
        int capacity = Config.GOLEM_STACKS.get();
        if (!spot.labeled()) {
            for (Pick pick : picks) {
                int slot = find(spot.storage, pick);
                if (slot < 0) continue;
                ItemStack taken = spot.storage.removeItem(slot, Math.min(pick.amount, spot.storage.getItem(slot).getCount()));
                if (taken.isEmpty()) continue;
                ItemStack left = golem.addCargo(taken, capacity);
                if (!left.isEmpty()) insert(spot.storage, left);
                runStacks++;
            }
            spot.storage.setChanged();
        }
        golem.tidyCargo();
        begin(Phase.IDLE);
    }

    /** Whether anything carried can go into this chest. */
    private boolean anyFits(ServerLevel level, Spot spot) {
        for (ItemStack stack : golem.cargo()) if (belongs(level, spot, stack) && room(spot.storage, stack) > 0) return true;
        return false;
    }

    /** A labeled chest takes what it is labeled for. A drop-off chest takes back only what has no labeled chest to go to. */
    private boolean belongs(ServerLevel level, Spot spot, ItemStack stack) {
        if (spot.labeled()) return spot.accepts(stack);
        for (Spot other : spots(level)) if (other.accepts(stack) && room(other.storage, stack) > 0) return false;
        return true;
    }

    private void atDest(ServerLevel level) {
        Spot spot = attend(level);
        if (spot == null) return;
        if (ticks < Config.GOLEM_CHEST_TICKS.get()) return;
        for (ItemStack stack : golem.cargo()) if (belongs(level, spot, stack)) insert(spot.storage, stack);
        golem.tidyCargo();
        begin(Phase.IDLE);
    }

    private void atPeek(ServerLevel level) {
        if (attend(level) == null) return;
        if (ticks >= PEEK_TICKS) pause(20 + golem.getRandom().nextInt(40));
    }

    // ----- going home -----

    private void goHome(ServerLevel level) {
        BlockPos home = golem.home();
        if (home == null) {
            golem.powerDown();
            return;
        }
        Vec3 centre = new Vec3(home.getX() + 0.5, home.getY() + 1 / 16.0, home.getZ() + 0.5);
        double dx = centre.x - golem.getX(), dz = centre.z - golem.getZ(), flat = dx * dx + dz * dz;
        boolean onLevel = Math.abs(centre.y - golem.getY()) < 0.6;
        if (flat < 0.3 * 0.3 && onLevel && golem.onGround()) {
            BlockState state = level.getBlockState(home);
            float yaw = state.getBlock() instanceof DockBlock ? state.getValue(DockBlock.FACING).toYRot() : golem.getYRot();
            golem.getNavigation().stop();
            golem.snapTo(centre.x, centre.y, centre.z, yaw, 0);
            golem.setYHeadRot(yaw);
            golem.setYBodyRot(yaw);
            golem.powerDown();
            return;
        }
        if (ticks > HOME_TICKS) {
            golem.powerDown();
            return;
        }
        if (!golem.getNavigation().isDone()) return;
        if (flat < 1.5 * 1.5 && onLevel) {
            // The path ends a little short of the dock's middle: the last step is taken straight.
            golem.getMoveControl().setWantedPosition(centre.x, centre.y, centre.z, 1.0);
            return;
        }
        if (ticks % 20 == 1) {
            Path path = repaths++ < 6 ? golem.getNavigation().createPath(home, 0) : null;
            if (path == null || !golem.getNavigation().moveTo(path, 1.0)) {
                if (repaths >= 6) golem.powerDown();
            }
        }
    }
}
