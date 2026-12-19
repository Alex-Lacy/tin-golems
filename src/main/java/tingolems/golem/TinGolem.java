package tingolems.golem;

import java.util.UUID;
import java.util.Optional;
import tingolems.domain.Domain;
import tingolems.Content;
import tingolems.chest.TinChestBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A tin golem. Switched off it is a statue standing wherever it stopped (normally on its home dock); switched on it
 * sorts: it takes items out of unlabeled tin chests and carries each to a chest labeled for it (see {@link GolemJob}).
 * It is the copper golem's sturdier cousin: more health, a longer reach, several stacks a trip, and it does not panic.
 */
public class TinGolem extends AbstractGolem implements ContainerUser {
    /** What the golem is doing, as far as its looks go. The first three, and powering down, hold it still. */
    public enum Mode {
        OFF, WAKING, POWERING_DOWN, IDLE, GETTING_ITEM, GETTING_NO_ITEM, DROPPING_ITEM, DROPPING_NO_ITEM, PROUD;

        public boolean still() {
            return this == OFF || this == WAKING || this == POWERING_DOWN;
        }
    }

    /** What the golem finds when it looks at its home. */
    public enum Dock { NONE, UNLOADED, UNPOWERED, POWERED }

    public static final int WAKE_TICKS = 30, SLEEP_TICKS = 30, PROUD_TICKS = 24, PACK = 3;
    private static final int STATUE_DOUBLE_HIT_TICKS = 10;
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(TinGolem.class, EntityDataSerializers.INT);

    private @Nullable BlockPos home;
    // Who owns the land under the dock, asked once a tick at most (path finding asks for every step).
    private long landTick = -1;
    private boolean landLive;
    private Optional<UUID> landOwner = Optional.empty();
    /** The stacks carried besides the one in hand. */
    private final List<ItemStack> pack = new ArrayList<>(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
    private final GolemJob job = new GolemJob(this);
    private int modeTicks;
    private @Nullable BlockPos openedChestPos;
    private long lastStatueHit = -100;
    private boolean leavingAsItem;

    // Client-side animation clocks.
    public final AnimationState idleAnimation = new AnimationState();
    public final AnimationState getItemAnimation = new AnimationState();
    public final AnimationState getNoItemAnimation = new AnimationState();
    public final AnimationState dropItemAnimation = new AnimationState();
    public final AnimationState dropNoItemAnimation = new AnimationState();
    public final AnimationState wakeAnimation = new AnimationState();
    public final AnimationState sleepAnimation = new AnimationState();
    public final AnimationState offAnimation = new AnimationState();
    public final AnimationState proudAnimation = new AnimationState();
    private int idleAnimationStartTick;

    public TinGolem(EntityType<? extends TinGolem> type, Level level) {
        super(type, level);
        getNavigation().setRequiredPathLength(128.0F);
        getNavigation().setMaxVisitedNodesMultiplier(4.0F);
        getNavigation().setCanOpenDoors(true);
        setPersistenceRequired();
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 16.0F);
        setPathfindingMalus(PathType.DAMAGING_IN_NEIGHBOR, 16.0F);
        setPathfindingMalus(PathType.FIRE, -1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    /** Chests of every kind. The golem works beside them and never walks over or stands on them. */
    public static boolean isChest(BlockState state) {
        return state.getBlock() instanceof AbstractChestBlock;
    }

    /** Ordinary walking, except that the top of a chest is not somewhere to walk: mobs would otherwise hop along a row of them. */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                nodeEvaluator = new WalkNodeEvaluator() {
                    @Override
                    public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
                        PathType type = super.getPathTypeOfMob(context, x, y, z, mob);
                        if (type == PathType.WALKABLE && isChest(context.getBlockState(new BlockPos(x, y - 1, z)))) return PathType.BLOCKED;
                        // Its way never leaves its own land. One that has ended up outside may walk back in.
                        if (type != PathType.BLOCKED && !onOwnLand(new BlockPos(x, y, z)) && onOwnLand(blockPosition())) return PathType.BLOCKED;
                        return type;
                    }
                };
                return new PathFinder(nodeEvaluator, maxVisitedNodes);
            }
        };
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6.0F, 0.02F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, Mode.OFF.ordinal());
    }

    // ----- mode -----

    public Mode mode() {
        return Mode.values()[Math.floorMod(entityData.get(MODE), Mode.values().length)];
    }

    public void setMode(Mode mode) {
        if (mode() != mode) {
            entityData.set(MODE, mode.ordinal());
            modeTicks = 0;
        }
    }

    public boolean active() {
        return !mode().still();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || mode().still();
    }

    /** Switches on: a second or so of waking up, then to work. */
    public void wake() {
        if (mode() != Mode.OFF) return;
        setMode(Mode.WAKING);
        playSound(Content.GOLEM_WAKE.get(), 1.0F, 1.0F);
        job.reset();
    }

    /** Switches off where it stands. */
    public void powerDown() {
        if (mode().still() && mode() != Mode.WAKING) return;
        closeChest();
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        setMode(Mode.POWERING_DOWN);
        playSound(Content.GOLEM_SLEEP.get(), 1.0F, 1.0F);
    }

    // ----- home -----

    public @Nullable BlockPos home() {
        return home;
    }

    public void setHome(@Nullable BlockPos home) {
        this.home = home == null ? null : home.immutable();
    }

    /** Looks at the home dock: gone, out of loaded range, or there with or without a signal. */
    public Dock dock() {
        if (home == null) return Dock.NONE;
        if (!level().isLoaded(home)) return Dock.UNLOADED;
        BlockState state = level().getBlockState(home);
        if (!(state.getBlock() instanceof DockBlock) || !(level().getBlockEntity(home) instanceof DockBlockEntity dock) || !getUUID().equals(dock.golem()))
            return Dock.NONE;
        return state.getValue(DockBlock.POWERED) ? Dock.POWERED : Dock.UNPOWERED;
    }

    /** The dock is gone: the golem stops where it is and has no home any more. */
    void loseHome() {
        home = null;
        powerDown();
    }

    /** Takes the dock away with the golem. If the dock's chunk is not loaded it is noted, and the dock goes when it loads. */
    private void removeDock() {
        if (home == null || !(level() instanceof ServerLevel server)) return;
        BlockPos at = home;
        home = null;
        if (server.isLoaded(at)) {
            if (server.getBlockState(at).getBlock() instanceof DockBlock && server.getBlockEntity(at) instanceof DockBlockEntity dock
                    && getUUID().equals(dock.golem())) server.destroyBlock(at, false);
        } else {
            DockOrphans.of(server).add(at);
        }
    }

    // ----- ticking -----

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            setupAnimationStates();
            return;
        }
        modeTicks++;
        switch (mode()) {
            case WAKING -> {
                if (modeTicks >= WAKE_TICKS) setMode(Mode.IDLE);
            }
            case POWERING_DOWN -> {
                if (modeTicks >= SLEEP_TICKS) setMode(Mode.OFF);
            }
            case PROUD -> {
                if (modeTicks >= PROUD_TICKS) setMode(Mode.IDLE);
            }
            case OFF -> {
                if ((tickCount + getId()) % 10 == 0) {
                    Dock dock = dock();
                    if (dock == Dock.NONE) home = null;
                    else if (dock == Dock.POWERED) wake();
                }
            }
            default -> {}
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        job.tick(level);
    }

    /** The golem celebrates an emptied drop-off chest. */
    void celebrate() {
        setMode(Mode.PROUD);
        playSound(Content.GOLEM_PROUD.get(), 0.8F, 1.0F);
        if (level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.WAX_OFF, getX(), getY() + 1.1, getZ(), 8, 0.3, 0.25, 0.3, 0.0);
    }

    /** What the golem is doing, in words, for test failures. */
    public String describeJob() {
        return mode() + " " + job.describe() + " cargo " + cargo();
    }

    // ----- cargo -----

    /** Everything carried: the stack in hand first, then the pack. Empty slots are left out. */
    public List<ItemStack> cargo() {
        List<ItemStack> out = new ArrayList<>(1 + PACK);
        if (!getMainHandItem().isEmpty()) out.add(getMainHandItem());
        for (ItemStack stack : pack) if (!stack.isEmpty()) out.add(stack);
        return out;
    }

    public boolean hasCargo() {
        if (!getMainHandItem().isEmpty()) return true;
        for (ItemStack stack : pack) if (!stack.isEmpty()) return true;
        return false;
    }

    /** Free carrying slots, out of the given number of slots in all. */
    public int freeSlots(int capacity) {
        return Math.max(0, Math.min(capacity, 1 + PACK) - cargo().size());
    }

    /** Takes a stack on, merging into what is already carried. Returns what did not fit. */
    public ItemStack addCargo(ItemStack stack, int capacity) {
        for (ItemStack held : cargo()) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            if (ItemStack.isSameItemSameComponents(held, stack) && held.getCount() < held.getMaxStackSize()) {
                int moved = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
                held.grow(moved);
                stack.shrink(moved);
            }
        }
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (freeSlots(capacity) <= 0) return stack;
        if (getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, stack);
            setGuaranteedDrop(EquipmentSlot.MAINHAND);
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < PACK; i++) {
            if (pack.get(i).isEmpty()) {
                pack.set(i, stack);
                return ItemStack.EMPTY;
            }
        }
        return stack;
    }

    /** Drops emptied stacks and makes sure something is in hand if anything is carried at all. */
    public void tidyCargo() {
        for (int i = 0; i < PACK; i++) if (pack.get(i).isEmpty()) pack.set(i, ItemStack.EMPTY);
        if (getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            for (int i = 0; i < PACK; i++) {
                if (!pack.get(i).isEmpty()) {
                    setItemSlot(EquipmentSlot.MAINHAND, pack.get(i));
                    setGuaranteedDrop(EquipmentSlot.MAINHAND);
                    pack.set(i, ItemStack.EMPTY);
                    break;
                }
            }
        }
    }

    /** Brings a carried stack that matches to the hand, so the golem is seen holding what it is about to deliver. */
    public void bringToHand(Predicate<ItemStack> wanted) {
        if (wanted.test(getMainHandItem())) return;
        for (int i = 0; i < PACK; i++) {
            if (!pack.get(i).isEmpty() && wanted.test(pack.get(i))) {
                ItemStack hand = getMainHandItem();
                setItemSlot(EquipmentSlot.MAINHAND, pack.get(i));
                setGuaranteedDrop(EquipmentSlot.MAINHAND);
                pack.set(i, hand);
                return;
            }
        }
    }

    private void dropCargo(ServerLevel level, @Nullable Vec3 towards) {
        for (ItemStack stack : cargo()) {
            if (towards != null) BehaviorUtils.throwItem(this, stack.copy(), towards);
            else spawnAtLocation(level, stack.copy());
        }
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        for (int i = 0; i < PACK; i++) pack.set(i, ItemStack.EMPTY);
    }

    // ----- players -----

    /**
     * Whether the golem may put its feet here: on the land its dock stands on, where its owner's protection covers it
     * and what it carries. Anywhere, where claims aren't live.
     */
    public boolean onOwnLand(BlockPos feet) {
        if (home == null || !(level() instanceof ServerLevel server)) return true;
        long now = server.getGameTime();
        if (now != landTick) {
            landTick = now;
            landLive = Domain.applies(server);
            landOwner = landLive ? Domain.owner(server, home) : Optional.empty();
        }
        return !landLive || landOwner.equals(Domain.owner(server, feet));
    }

    /** An empty hand takes whatever the golem is carrying, if the player may use things on the land its dock stands on. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).isEmpty() && hasCargo()) {
            if (level() instanceof ServerLevel server) {
                if (player.isSpectator() || home != null && !Domain.mayUse(server, home, player)) return InteractionResult.FAIL;
                dropCargo(server, player.position());
                job.reset();
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        // Players are answered by the land the dock stands on, wherever the golem happens to be standing, and for every
        // kind of hit: a statue is handled here, before the damage events a land protection mod would hear.
        if (source.getEntity() instanceof Player attacker && home != null && !Domain.mayBreak(level, home, attacker)) return false;
        if (mode() != Mode.OFF) return super.hurtServer(level, source, damage);
        // A statue shrugs off everything but a player's hand: two quick hits knock it loose as an item.
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        if (!(source.getEntity() instanceof Player player) || !source.isDirect()) return false;
        if (player.hasInfiniteMaterials()) {
            breakStatue(level, false);
            return true;
        }
        long now = level.getGameTime();
        if (now - lastStatueHit > STATUE_DOUBLE_HIT_TICKS) {
            lastStatueHit = now;
            playSound(Content.GOLEM_HIT.get(), 1.0F, 1.0F);
            level.sendParticles(ParticleTypes.WAX_OFF, getX(), getY() + 0.6, getZ(), 4, 0.2, 0.3, 0.2, 0.0);
            return true;
        }
        breakStatue(level, true);
        return true;
    }

    private void breakStatue(ServerLevel level, boolean drop) {
        playSound(Content.GOLEM_BREAK.get(), 1.0F, 1.0F);
        level.levelEvent(2001, blockPosition(), Block.getId(Content.TIN_CHEST.get().defaultBlockState()));
        dropCargo(level, null);
        if (drop) spawnAtLocation(level, asItem());
        leavingAsItem = true;
        removeDock();
        discard();
    }

    /** The golem as the item that places it, keeping its name. */
    public ItemStack asItem() {
        ItemStack stack = new ItemStack(Content.TIN_GOLEM_ITEM.get());
        if (hasCustomName()) stack.set(DataComponents.CUSTOM_NAME, getCustomName());
        return stack;
    }

    @Override
    public @Nullable ItemStack getPickResult() {
        return asItem();
    }

    /** A golem that is destroyed falls apart into its item: the work to build it is not lost, only its place. */
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server && !leavingAsItem) {
            leavingAsItem = true;
            closeChest();
            dropCargo(server, null);
            spawnAtLocation(server, asItem());
            removeDock();
        }
        super.die(source);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (reason.shouldDestroy()) {
            closeChest();
            removeDock();
        }
        super.remove(reason);
    }

    @Override
    protected void actuallyHurt(ServerLevel level, DamageSource source, float damage) {
        super.actuallyHurt(level, source, damage);
        if (active() && mode() != Mode.IDLE) job.interrupted();
    }

    @Override
    public boolean isPushable() {
        return mode() != Mode.OFF && super.isPushable();
    }

    /** A statue is solid: it can be stood on and walked into like a block. */
    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        return mode() == Mode.OFF;
    }

    @Override
    public void knockback(double power, double xd, double zd, DamageSource source, float damage) {
        if (mode() != Mode.OFF) super.knockback(power, xd, zd, source, damage);
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    // ----- chests -----

    public void setOpenedChestPos(BlockPos pos) {
        openedChestPos = pos;
    }

    public @Nullable BlockPos openedChestPos() {
        return openedChestPos;
    }

    /** Shuts whatever chest the golem holds open. */
    public void closeChest() {
        if (openedChestPos == null) return;
        var storage = TinChestBlock.storage(level(), openedChestPos);
        if (storage != null && storage.getEntitiesWithContainerOpen().contains(this)) storage.stopOpen(this);
        openedChestPos = null;
    }

    @Override
    public boolean hasContainerOpen(ContainerOpenersCounter container, BlockPos pos) {
        if (openedChestPos == null) return false;
        if (openedChestPos.equals(pos)) return true;
        BlockState state = level().getBlockState(openedChestPos);
        return state.getBlock() instanceof TinChestBlock && pos.equals(TinChestBlock.partner(state, openedChestPos));
    }

    @Override
    public double getContainerInteractionRange() {
        return 4.0;
    }

    // ----- sounds -----

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Content.GOLEM_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Content.GOLEM_BREAK.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(Content.GOLEM_STEP.get(), 0.6F, 1.0F);
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.NEUTRAL;
    }

    // ----- saving -----

    @Override
    public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (home != null) output.store("home", BlockPos.CODEC, home);
        output.putBoolean("on", active());
        output.store("pack", ItemStack.OPTIONAL_CODEC.listOf(), List.copyOf(pack));
    }

    @Override
    public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        home = input.read("home", BlockPos.CODEC).orElse(null);
        entityData.set(MODE, (input.getBooleanOr("on", false) ? Mode.IDLE : Mode.OFF).ordinal());
        List<ItemStack> saved = input.read("pack", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        for (int i = 0; i < PACK; i++) pack.set(i, i < saved.size() ? saved.get(i) : ItemStack.EMPTY);
    }

    // ----- client animation -----

    private void setupAnimationStates() {
        Mode mode = mode();
        boolean idle = mode == Mode.IDLE;
        if (!idle) {
            idleAnimation.stop();
            idleAnimationStartTick = 0;
        }
        getItemAnimation.animateWhen(mode == Mode.GETTING_ITEM, tickCount);
        getNoItemAnimation.animateWhen(mode == Mode.GETTING_NO_ITEM, tickCount);
        dropItemAnimation.animateWhen(mode == Mode.DROPPING_ITEM, tickCount);
        dropNoItemAnimation.animateWhen(mode == Mode.DROPPING_NO_ITEM, tickCount);
        wakeAnimation.animateWhen(mode == Mode.WAKING, tickCount);
        sleepAnimation.animateWhen(mode == Mode.POWERING_DOWN, tickCount);
        offAnimation.animateWhen(mode == Mode.OFF, tickCount);
        proudAnimation.animateWhen(mode == Mode.PROUD, tickCount);
        if (idle) {
            // Every ten seconds or so the head spins once, as the copper golem's does.
            if (idleAnimationStartTick == tickCount) {
                idleAnimation.start(tickCount);
            } else if (idleAnimationStartTick == 0) {
                idleAnimationStartTick = tickCount + random.nextInt(200, 240);
            }
            if (tickCount == idleAnimationStartTick + 10) {
                if (!isSilent()) level().playLocalSound(getX(), getY(), getZ(), Content.GOLEM_SPIN.get(), getSoundSource(), 1.0F, 1.0F, false);
                idleAnimationStartTick = 0;
            }
        }
    }
}
