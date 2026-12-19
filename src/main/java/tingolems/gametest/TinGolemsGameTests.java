package tingolems.gametest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import tingolems.Config;
import tingolems.Content;
import tingolems.TinGolems;
import tingolems.chest.TinChestBlock;
import tingolems.chest.TinChestBlockEntity;
import tingolems.golem.DockBlock;
import tingolems.golem.TinGolem;
import tingolems.retrieval.RetrievalBlock;
import tingolems.retrieval.RetrievalBlockEntity;
import tingolems.retrieval.RetrievalMenu;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.Tags;
import tingolems.chest.TinChestMenu;
import java.util.Optional;
import net.minecraft.world.level.LevelAccessor;
import org.jspecify.annotations.Nullable;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import tingolems.chest.WirelessIndex;
import tingolems.domain.Domain;
import tingolems.golem.DockOrphans;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * In-game checks, run by {@code ./gradlew runGameTestServer}. Each test gets a 15 by 15 stone floor; positions are
 * relative to its corner, and y = 1 is the first layer of air above it.
 */
public final class TinGolemsGameTests {
    private static final DeferredRegister<MapCodec<? extends GameTestInstance>> TYPES = DeferredRegister.create(Registries.TEST_INSTANCE_TYPE, TinGolems.MOD_ID);

    static {
        TYPES.register("function", () -> Instance.CODEC);
    }

    /** Empty ground on every side of a test's floor: more than a golem's work area or a retrieval block's longest reach. */
    private static final int MARGIN = 48;

    private TinGolemsGameTests() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(TinGolemsGameTests::onRegister);
    }

    private static void onRegister(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(TinGolems.id("default"));
        add(event, env, "chest_holds_more_and_labels", 20, TinGolemsGameTests::chestHoldsMoreAndLabels);
        add(event, env, "pair_shares_one_label", 20, TinGolemsGameTests::pairSharesOneLabel);
        add(event, env, "frame_is_labeled_by_sneak_click", 20, TinGolemsGameTests::frameClicks);
        add(event, env, "tin_chest_passes_for_a_vanilla_chest", 20, TinGolemsGameTests::passesForVanillaChest);
        add(event, env, "copper_golem_delivers_by_label", 1600, TinGolemsGameTests::copperGolemDelivers);
        add(event, env, "tin_and_wireless_do_not_pair", 20, TinGolemsGameTests::kindsDoNotPair);
        add(event, env, "broken_chest_gives_label_back", 20, TinGolemsGameTests::brokenChestGivesLabelBack);
        add(event, env, "golem_sorts_into_labeled_chests", 1200, TinGolemsGameTests::golemSorts);
        add(event, env, "golem_carries_several_stacks", 1200, TinGolemsGameTests::golemCarriesSeveralStacks);
        add(event, env, "golem_keeps_off_chests", 1200, TinGolemsGameTests::golemKeepsOffChests);
        add(event, env, "golem_reaches_raised_chest", 1200, TinGolemsGameTests::golemReachesRaisedChest);
        add(event, env, "golem_walks_round_a_wall", 1200, TinGolemsGameTests::golemWalksRoundAWall);
        add(event, env, "golem_stays_statue_without_signal", 100, TinGolemsGameTests::golemStaysStatue);
        add(event, env, "golem_goes_home_when_signal_stops", 600, TinGolemsGameTests::golemGoesHome);
        add(event, env, "breaking_dock_leaves_statue", 200, TinGolemsGameTests::breakingDockLeavesStatue);
        add(event, env, "breaking_golem_removes_dock", 60, TinGolemsGameTests::breakingGolemRemovesDock);
        add(event, env, "killing_golem_removes_dock", 200, TinGolemsGameTests::killingGolemRemovesDock);
        add(event, env, "two_golems_share_the_work", 1200, TinGolemsGameTests::twoGolemsShare);
        add(event, env, "retrieval_reads_only_wireless_chests", 40, TinGolemsGameTests::retrievalReadsOnlyWireless);
        add(event, env, "retrieval_needs_fuel_and_burns_slowly", 40, TinGolemsGameTests::retrievalFuel);
        add(event, env, "retrieval_range_follows_card", 40, TinGolemsGameTests::retrievalRange);
        add(event, env, "retrieval_takes_items_out", 40, TinGolemsGameTests::retrievalTakes);
        add(event, env, "retrieval_accepts_only_coal_from_hoppers", 20, TinGolemsGameTests::retrievalHopperRules);
        add(event, env, "recipes_load", 20, TinGolemsGameTests::recipesLoad);
        add(event, env, "wireless_index_is_current_when_saved", 20, TinGolemsGameTests::wirelessIndexIsCurrentWhenSaved);
        add(event, env, "new_dock_is_not_an_orphan", 40, TinGolemsGameTests::newDockIsNotAnOrphan);
        add(event, env, "label_click_respects_other_mods", 20, TinGolemsGameTests::labelClickRespectsOtherMods);
        add(event, env, "spectators_cannot_take_or_label", 40, TinGolemsGameTests::spectatorsCannotTakeOrLabel);
        add(event, env, "unknown_dominion_version_uses_nothing", 20, TinGolemsGameTests::unknownDominionUsesNothing);
        add(event, env, "old_dominion_leaves_other_worlds_alone", 20, TinGolemsGameTests::oldDominionLeavesOtherWorldsAlone);

        // With Dominion: a stand-in for its API in development runs lets these tests claim land. They run in a batch of
        // their own, so their claims never touch the tests above.
        if (claimHook() != null) {
            Holder<TestEnvironmentDefinition<?>> dominion = event.registerEnvironment(TinGolems.id("dominion"));
            add(event, dominion, "golem_keeps_to_its_owners_land", 1200, TinGolemsGameTests::golemKeepsToItsLand);
            add(event, dominion, "retrieval_keeps_to_its_owners_land", 40, TinGolemsGameTests::retrievalKeepsToItsLand);
            add(event, dominion, "range_card_iv_reaches_outposts", 1200, TinGolemsGameTests::cardFourReachesOutposts);
            add(event, dominion, "retrieval_screen_closes_when_land_changes_hands", 40, TinGolemsGameTests::retrievalClosesWhenLandChangesHands);
            add(event, dominion, "retrieval_screen_closes_when_trust_is_withdrawn", 40, TinGolemsGameTests::retrievalClosesWhenTrustIsWithdrawn);
            add(event, dominion, "strangers_cannot_label_chests", 20, TinGolemsGameTests::strangersCannotLabel);
            add(event, dominion, "golem_keeps_its_feet_on_its_land", 800, TinGolemsGameTests::golemKeepsItsFeetOnItsLand);
            add(event, dominion, "strangers_cannot_break_a_statue_or_take_cargo", 20, TinGolemsGameTests::strangersCannotBreakStatue);
        }
    }

    private static void add(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> env, String name, int ticks, Consumer<GameTestHelper> body) {
        TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                env, Level.OVERWORLD, TinGolems.id("floor"), ticks, 0, true, Rotation.NONE, false, 1, 1, false, 0);
        BODIES.put(name, body);
        event.registerTest(TinGolems.id(name), new Instance(data, name, body));
    }

    // ----- helpers -----

    /**
     * A position on the test floor. The floor sits in the middle of a much larger empty plot, so that one test's
     * golems and retrieval blocks cannot reach the chests of the test next door.
     */
    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x + MARGIN, y, z + MARGIN);
    }

    private static void check(GameTestHelper helper, boolean ok, String message) {
        if (!ok) throw helper.assertionException(Component.literal(message));
    }

    private static TinChestBlockEntity chest(GameTestHelper helper, int x, int y, int z, boolean wireless, Item label) {
        BlockPos pos = at(x, y, z);
        helper.setBlock(pos, (wireless ? Content.WIRELESS_TIN_CHEST : Content.TIN_CHEST).get().defaultBlockState());
        TinChestBlockEntity chest = helper.getBlockEntity(pos, TinChestBlockEntity.class);
        if (label != null) chest.setLabel(new ItemStack(label));
        return chest;
    }

    private static int count(Container container, Item item) {
        int total = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++)
            if (container.getItem(slot).is(item)) total += container.getItem(slot).getCount();
        return total;
    }

    /** Puts a golem's home dock down, as placing the Tin Golem item does, and returns the golem. */
    private static TinGolem dock(GameTestHelper helper, int x, int y, int z) {
        BlockPos pos = at(x, y, z);
        helper.setBlock(pos, Content.DOCK.get().defaultBlockState());
        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(pos);
        BlockState state = level.getBlockState(abs);
        state.getBlock().setPlacedBy(level, abs, state, null, new ItemStack(Content.TIN_GOLEM_ITEM.get()));
        List<TinGolem> golems = level.getEntitiesOfClass(TinGolem.class, new net.minecraft.world.phys.AABB(abs).inflate(0.5));
        check(helper, golems.size() == 1, "placing a dock made " + golems.size() + " golems");
        return golems.getFirst();
    }

    private static void power(GameTestHelper helper, int x, int y, int z) {
        helper.setBlock(at(x, y, z), Blocks.REDSTONE_BLOCK);
    }

    // ----- chests -----

    private static void chestHoldsMoreAndLabels(GameTestHelper helper) {
        TinChestBlockEntity chest = chest(helper, 1, 1, 1, false, null);
        helper.assertBlockPresent(Blocks.SMOOTH_STONE, at(7, 0, 7)); // the test floor itself
        check(helper, chest.getContainerSize() == 36, "a tin chest has " + chest.getContainerSize() + " slots, not 36");
        check(helper, !chest.isLabeled(), "a new chest is labeled");
        chest.setLabel(new ItemStack(Items.IRON_INGOT, 5));
        check(helper, chest.isLabeled() && chest.label().getCount() == 1, "the label is not one item");
        check(helper, chest.accepts(new ItemStack(Items.IRON_INGOT, 64)), "an iron-labeled chest refuses iron");
        check(helper, !chest.accepts(new ItemStack(Items.GOLD_INGOT)), "an iron-labeled chest accepts gold");
        ItemStack back = chest.takeLabel();
        check(helper, back.is(Items.IRON_INGOT) && back.getCount() == 1 && !chest.isLabeled(), "taking the label did not give it back");
        // Other mods find inventories through this, not through the block entity.
        ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, chest.getBlockPos(), null);
        check(helper, items != null && items.size() == 36, "other mods do not see a tin chest as a 36-slot inventory");
        chest.setItem(5, new ItemStack(Items.REDSTONE, 7));
        check(helper, items.getResource(5).is(Items.REDSTONE) && items.getAmountAsLong(5) == 7, "other mods do not see what a tin chest holds");
        helper.succeed();
    }

    /**
     * Whatever other mods and vanilla look at to decide "this is a chest" holds for a tin chest: its block, block
     * entity, tags, menu and the count of who has it open.
     */
    private static void passesForVanillaChest(GameTestHelper helper) {
        TinChestBlockEntity single = chest(helper, 5, 1, 1, true, null);
        TinChestBlockEntity[] pair = pair(helper, false);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        for (TinChestBlockEntity chest : new TinChestBlockEntity[] {single, pair[0]}) {
            BlockPos pos = chest.getBlockPos();
            BlockState state = level.getBlockState(pos);
            int stacks = chest == single ? 36 : 72;
            String what = chest == single ? "a tin chest" : "a pair";
            check(helper, state.getBlock() instanceof ChestBlock && level.getBlockEntity(pos) instanceof ChestBlockEntity, what + " is not a chest block");
            check(helper, state.is(Tags.Blocks.CHESTS) && state.is(BlockTags.GUARDED_BY_PIGLINS), what + " is missing a chest tag");
            check(helper, new ItemStack(state.getBlock()).is(Tags.Items.CHESTS), what + "'s item is missing the chest tag");

            MenuProvider provider = state.getMenuProvider(level, pos);
            check(helper, provider != null, what + " offers no menu");
            player.getInventory().clearContent();
            Container storage = TinChestBlock.storage(level, pos);
            storage.setItem(0, new ItemStack(Items.GOLD_INGOT, 9));
            player.getInventory().setItem(9, new ItemStack(Items.COPPER_INGOT, 5));
            AbstractContainerMenu opened = provider.createMenu(1, player.getInventory(), player);
            check(helper, opened instanceof ChestMenu, what + " does not open vanilla's chest menu");
            ChestMenu menu = (ChestMenu) opened;
            player.containerMenu = menu;
            check(helper, menu.getRowCount() * 9 == stacks && menu.getContainer().getContainerSize() == stacks, what + "'s menu reports " + menu.getRowCount() + " rows");
            check(helper, menu.slots.size() == stacks + 36, what + "'s menu has " + menu.slots.size() + " slots");
            java.util.Set<Long> spots = new java.util.HashSet<>();
            for (int index = 0; index < menu.slots.size(); index++) {
                Slot slot = menu.slots.get(index);
                check(helper, (slot.container == player.getInventory()) == (index >= stacks), "slot " + index + " of " + what + " is on the wrong side");
                check(helper, slot.x >= 8 && slot.x + 16 <= TinChestMenu.WIDTH - 8 && slot.y >= 18, "slot " + index + " of " + what + " sits off the screen");
                check(helper, spots.add((long) slot.x << 32 | slot.y), "two slots of " + what + " sit on top of each other");
            }
            // Shift-clicks go the right way, and the chest itself knows it is open (cats, comparators and mods read this).
            menu.quickMoveStack(player, 0);
            check(helper, storage.getItem(0).isEmpty() && player.getInventory().countItem(Items.GOLD_INGOT) == 9, "a shift-click did not take from " + what);
            menu.quickMoveStack(player, stacks);
            check(helper, count(storage, Items.COPPER_INGOT) == 5, "a shift-click did not put into " + what);
            check(helper, ChestBlockEntity.getOpenCount(level, pos) == 1, what + " does not count as open while its menu is");
            menu.removed(player);
            player.containerMenu = player.inventoryMenu;
            check(helper, ChestBlockEntity.getOpenCount(level, pos) == 0, what + " still counts as open after closing");
        }
        helper.succeed();
    }

    private static TinChestBlockEntity[] pair(GameTestHelper helper, boolean wireless) {
        BlockState base = (wireless ? Content.WIRELESS_TIN_CHEST : Content.TIN_CHEST).get().defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
        // Facing south, the left half's partner is to its west.
        helper.setBlock(at(2, 1, 1), base.setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.setBlock(at(1, 1, 1), base.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        return new TinChestBlockEntity[] {
                helper.getBlockEntity(at(2, 1, 1), TinChestBlockEntity.class), helper.getBlockEntity(at(1, 1, 1), TinChestBlockEntity.class)};
    }

    /** A sneaking right-click at a point of a chest's front face, given in sixteenths from the face's left edge as the player sees it. */
    private static boolean clickFront(GameTestHelper helper, Player player, BlockPos relative, double across, double up) {
        BlockPos pos = helper.absolutePos(relative);
        BlockState state = helper.getLevel().getBlockState(pos);
        Direction facing = state.getValue(ChestBlock.FACING), right = facing.getCounterClockWise();
        Vec3 centre = Vec3.atCenterOf(pos);
        Vec3 hit = new Vec3(centre.x + facing.getStepX() * 0.5 + right.getStepX() * (across / 16 - 0.5), pos.getY() + up / 16,
                centre.z + facing.getStepZ() * 0.5 + right.getStepZ() * (across / 16 - 0.5));
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, new BlockHitResult(hit, facing, pos, false));
        TinChestBlock.onRightClickBlock(event);
        return event.isCanceled();
    }

    /** The frame is the only way to label a chest: sneak and right-click it with an item, or empty-handed to clear it. */
    private static void frameClicks(GameTestHelper helper) {
        TinChestBlockEntity single = chest(helper, 6, 1, 1, false, null);
        TinChestBlockEntity[] pair = pair(helper, true);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 5));

        check(helper, !clickFront(helper, player, at(6, 1, 1), 8, 5), "a click without sneaking labeled the chest");
        player.setShiftKeyDown(true);
        check(helper, !clickFront(helper, player, at(6, 1, 1), 2, 5), "a click beside the frame labeled the chest");
        check(helper, !clickFront(helper, player, at(6, 1, 1), 8, 12), "a click on the lid labeled the chest");
        check(helper, !single.isLabeled(), "the chest was labeled by a click that missed the frame");
        check(helper, clickFront(helper, player, at(6, 1, 1), 8, 5), "a sneak-click on the frame did nothing");
        check(helper, single.label().is(Items.DIAMOND) && single.label().getCount() == 1, "the frame holds " + single.label());
        check(helper, player.getMainHandItem().getCount() == 4, "labeling took " + (5 - player.getMainHandItem().getCount()) + " items, not one");
        check(helper, !clickFront(helper, player, at(6, 1, 1), 8, 5), "labeling twice with the same item took another");

        // A pair's frame straddles the seam: the half of it on each chest counts, the outer halves of the fronts do not.
        BlockPos left = at(2, 1, 1), rightHalf = at(1, 1, 1);
        check(helper, !clickFront(helper, player, left, 8, 5) && !clickFront(helper, player, rightHalf, 8, 5), "the middle of one half of a pair counted as its frame");
        boolean leftSeamIsLow = helper.getLevel().getBlockState(helper.absolutePos(left)).getValue(ChestBlock.TYPE) == ChestType.LEFT;
        check(helper, clickFront(helper, player, left, leftSeamIsLow ? 2 : 14, 5), "the frame's half on the left chest did nothing");
        check(helper, pair[0].label().is(Items.DIAMOND) && pair[1].label().is(Items.DIAMOND), "the pair is not labeled on both halves");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
        check(helper, clickFront(helper, player, rightHalf, leftSeamIsLow ? 14 : 2, 5), "the frame's half on the right chest did nothing");
        check(helper, pair[0].label().is(Items.EMERALD), "a new label did not replace the old one");
        check(helper, player.getInventory().countItem(Items.DIAMOND) == 1, "the old label did not come back");

        // Empty-handed, a sneak-click takes the label out again.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int before = player.getInventory().countItem(Items.DIAMOND);
        BlockPos pos = helper.absolutePos(at(6, 1, 1));
        BlockState state = helper.getLevel().getBlockState(pos);
        Direction facing = state.getValue(ChestBlock.FACING);
        Vec3 hit = Vec3.atCenterOf(pos).add(facing.getStepX() * 0.5, -0.5 + 5 / 16.0, facing.getStepZ() * 0.5);
        state.useWithoutItem(helper.getLevel(), player, new BlockHitResult(hit, facing, pos, false));
        check(helper, !single.isLabeled(), "an empty-handed sneak-click left the label in");
        check(helper, player.getInventory().countItem(Items.DIAMOND) == before + 1, "the label did not come back to the player");
        helper.succeed();
    }

    /** Copper golems deliver to tin chests, and a label counts for them too. */
    private static void copperGolemDelivers(GameTestHelper helper) {
        BlockPos from = at(2, 1, 2);
        helper.setBlock(from, Blocks.COPPER_CHEST.weathering().unaffected().defaultBlockState());
        helper.getBlockEntity(from, net.minecraft.world.level.block.entity.ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 16));
        TinChestBlockEntity emeralds = chest(helper, 5, 1, 2, false, Items.EMERALD);   // nearer, empty, and not for diamonds
        TinChestBlockEntity diamonds = chest(helper, 10, 1, 8, true, Items.DIAMOND);
        helper.spawn(EntityTypes.COPPER_GOLEM, at(3, 1, 4));
        helper.succeedWhen(() -> {
            check(helper, count(emeralds, Items.DIAMOND) == 0, "the copper golem put diamonds in the emerald chest");
            check(helper, count(diamonds, Items.DIAMOND) == 16, "the diamond chest holds " + count(diamonds, Items.DIAMOND) + " diamonds");
        });
    }

    private static void pairSharesOneLabel(GameTestHelper helper) {
        TinChestBlockEntity[] pair = pair(helper, false);
        Container storage = TinChestBlock.storage(helper.getLevel(), pair[0].getBlockPos());
        check(helper, storage != null && storage.getContainerSize() == 72, "a pair does not hold 72 stacks");
        for (TinChestBlockEntity half : pair) {
            ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, half.getBlockPos(), Direction.UP);
            check(helper, items != null && items.size() == 72, "other mods do not see a pair as one 72-slot inventory");
        }
        pair[0].setLabel(new ItemStack(Items.COAL));
        check(helper, pair[1].label().is(Items.COAL), "the other half does not show the label");
        pair[1].setLabel(new ItemStack(Items.DIAMOND));
        check(helper, pair[0].label().is(Items.DIAMOND) && pair[0].ownLabel().isEmpty(), "relabeling from the other half left two labels");
        // Break the half that holds the label: it moves to the half that is left, and nothing drops.
        helper.getLevel().destroyBlock(pair[1].getBlockPos(), false);
        TinChestBlockEntity left = helper.getBlockEntity(at(2, 1, 1), TinChestBlockEntity.class);
        check(helper, left.label().is(Items.DIAMOND), "the label was lost with its half of the pair");
        helper.assertItemEntityNotPresent(Items.DIAMOND);
        helper.succeed();
    }

    private static void kindsDoNotPair(GameTestHelper helper) {
        helper.setBlock(at(1, 1, 1), Content.TIN_CHEST.get().defaultBlockState());
        helper.placeBlock(at(2, 1, 1), Content.WIRELESS_TIN_CHEST.get(), Direction.UP);
        BlockState placed = helper.getBlockState(at(2, 1, 1));
        if (placed.getBlock() instanceof TinChestBlock) check(helper, placed.getValue(ChestBlock.TYPE) == ChestType.SINGLE, "a tin chest paired with a wireless one");
        check(helper, !Content.TIN_CHEST.get().chestCanConnectTo(Content.WIRELESS_TIN_CHEST.get().defaultBlockState()), "tin and wireless chests can connect");
        check(helper, Content.TIN_CHEST.get().chestCanConnectTo(Content.TIN_CHEST.get().defaultBlockState()), "tin chests cannot connect to each other");
        helper.succeed();
    }

    private static void brokenChestGivesLabelBack(GameTestHelper helper) {
        TinChestBlockEntity chest = chest(helper, 1, 1, 1, false, Items.EMERALD);
        chest.setItem(0, new ItemStack(Items.STICK, 3));
        helper.getLevel().destroyBlock(chest.getBlockPos(), false);
        helper.runAfterDelay(2, () -> {
            helper.assertItemEntityPresent(Items.EMERALD);
            helper.assertItemEntityPresent(Items.STICK);
            helper.succeed();
        });
    }

    // ----- golem -----

    private static void golemSorts(GameTestHelper helper) {
        TinChestBlockEntity drop = chest(helper, 5, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        drop.setItem(3, new ItemStack(Items.DIRT, 16));
        drop.setItem(7, new ItemStack(Items.COBBLESTONE, 10)); // nowhere to go: it must stay
        TinChestBlockEntity iron = chest(helper, 12, 1, 6, false, Items.IRON_INGOT);
        TinChestBlockEntity dirt = chest(helper, 5, 1, 12, true, Items.DIRT);
        TinGolem golem = dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        helper.succeedWhen(() -> {
            check(helper, count(iron, Items.IRON_INGOT) == 64, "iron chest holds " + count(iron, Items.IRON_INGOT) + " iron");
            check(helper, count(dirt, Items.DIRT) == 16, "dirt chest holds " + count(dirt, Items.DIRT) + " dirt");
            check(helper, count(drop, Items.COBBLESTONE) == 10, "the cobblestone was moved");
            check(helper, count(iron, Items.DIRT) + count(iron, Items.COBBLESTONE) + count(dirt, Items.IRON_INGOT) + count(dirt, Items.COBBLESTONE) == 0,
                    "something went into a chest labeled for something else");
            check(helper, !golem.hasCargo(), "the golem is still carrying something");
        });
    }

    /** A row of chests against a wall, with gaps: the short way between the gaps is over the chests, and the golem must not take it. */
    private static void golemKeepsOffChests(GameTestHelper helper) {
        for (int x = 1; x <= 13; x++) helper.setBlock(at(x, 1, 0), Blocks.STONE);
        TinChestBlockEntity drop = chest(helper, 2, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        drop.setItem(1, new ItemStack(Items.DIRT, 64));
        drop.setItem(2, new ItemStack(Items.COBBLESTONE, 64));
        chest(helper, 4, 1, 1, false, Items.GOLD_INGOT);
        TinChestBlockEntity iron = chest(helper, 6, 1, 1, false, Items.IRON_INGOT);
        TinChestBlockEntity dirt = chest(helper, 8, 1, 1, false, Items.DIRT);
        TinChestBlockEntity cobble = chest(helper, 10, 1, 1, false, Items.COBBLESTONE);
        TinGolem golem = dock(helper, 7, 1, 6);
        power(helper, 7, 1, 7);
        double floor = golem.getY();
        helper.onEachTick(() -> check(helper, golem.getY() < floor + 0.4, "the golem climbed up to " + golem.position() + ", " + golem.describeJob()));
        helper.succeedWhen(() -> {
            check(helper, count(iron, Items.IRON_INGOT) == 64 && count(dirt, Items.DIRT) == 64 && count(cobble, Items.COBBLESTONE) == 64, "not everything is sorted yet");
            check(helper, !golem.hasCargo(), "the golem is still carrying something");
        });
    }

    private static void golemCarriesSeveralStacks(GameTestHelper helper) {
        TinChestBlockEntity drop = chest(helper, 3, 1, 1, false, null);
        for (int slot = 0; slot < 4; slot++) drop.setItem(slot, new ItemStack(Items.IRON_INGOT, 64));
        TinChestBlockEntity iron = chest(helper, 12, 1, 12, false, Items.IRON_INGOT);
        TinGolem golem = dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        int[] most = {0};
        helper.onEachTick(() -> {
            int carried = 0;
            for (ItemStack stack : golem.cargo()) carried += stack.getCount();
            most[0] = Math.max(most[0], carried);
        });
        helper.succeedWhen(() -> {
            check(helper, count(iron, Items.IRON_INGOT) == 256, "iron chest holds " + count(iron, Items.IRON_INGOT) + " of 256; golem " + golem.describeJob());
            check(helper, most[0] == 64 * Config.GOLEM_STACKS.get(), "the golem carried at most " + most[0] + " items at once");
        });
    }

    private static void golemReachesRaisedChest(GameTestHelper helper) {
        TinChestBlockEntity drop = chest(helper, 4, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.GOLD_INGOT, 20));
        // A labeled chest stacked two high on another: the top one is above the golem's head.
        chest(helper, 10, 1, 10, false, Items.STONE);
        TinChestBlockEntity high = chest(helper, 10, 3, 10, false, Items.GOLD_INGOT);
        helper.setBlock(at(10, 2, 10), Blocks.SMOOTH_STONE);
        TinGolem golem = dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        helper.succeedWhen(() -> check(helper, count(high, Items.GOLD_INGOT) == 20, "raised chest holds " + count(high, Items.GOLD_INGOT) + " gold; golem "
                + golem.describeJob()));
    }

    private static void golemWalksRoundAWall(GameTestHelper helper) {
        TinChestBlockEntity drop = chest(helper, 3, 1, 3, false, null);
        drop.setItem(0, new ItemStack(Items.REDSTONE, 40));
        TinChestBlockEntity red = chest(helper, 12, 1, 7, false, Items.REDSTONE);
        // A wall across the floor with one gap at the far end.
        for (int z = 0; z < 13; z++) for (int y = 1; y <= 3; y++) helper.setBlock(at(8, y, z), Blocks.STONE_BRICKS);
        dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        helper.succeedWhen(() -> check(helper, count(red, Items.REDSTONE) == 40, "chest behind the wall holds " + count(red, Items.REDSTONE) + " redstone"));
    }

    private static void golemStaysStatue(GameTestHelper helper) {
        TinChestBlockEntity drop = chest(helper, 5, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        chest(helper, 9, 1, 5, false, Items.IRON_INGOT);
        TinGolem golem = dock(helper, 1, 1, 1);
        BlockPos start = golem.blockPosition();
        helper.runAfterDelay(80, () -> {
            check(helper, golem.mode() == TinGolem.Mode.OFF, "an unpowered golem is " + golem.mode());
            check(helper, golem.blockPosition().equals(start), "an unpowered golem moved");
            check(helper, count(drop, Items.IRON_INGOT) == 8, "an unpowered golem sorted");
            helper.succeed();
        });
    }

    private static void golemGoesHome(GameTestHelper helper) {
        TinGolem golem = dock(helper, 1, 1, 1);
        BlockPos home = golem.blockPosition();
        power(helper, 1, 1, 0);
        helper.runAfterDelay(150, () -> {
            check(helper, golem.active(), "a powered golem is " + golem.mode());
            helper.setBlock(at(1, 1, 0), Blocks.AIR);
        });
        helper.runAfterDelay(151, () -> helper.succeedWhen(() -> {
            check(helper, golem.mode() == TinGolem.Mode.OFF, "the golem is " + golem.mode());
            check(helper, golem.blockPosition().equals(home), "the golem switched off away from its dock");
            check(helper, Math.abs(golem.getX() - (home.getX() + 0.5)) < 0.01 && Math.abs(golem.getZ() - (home.getZ() + 0.5)) < 0.01, "the golem is not centred on its dock");
        }));
    }

    private static void breakingDockLeavesStatue(GameTestHelper helper) {
        TinGolem golem = dock(helper, 4, 1, 4);
        power(helper, 4, 1, 3);
        helper.runAfterDelay(60, () -> {
            check(helper, golem.active(), "a powered golem is " + golem.mode());
            helper.getLevel().destroyBlock(helper.absolutePos(at(4, 1, 4)), true);
        });
        helper.runAfterDelay(61, () -> helper.succeedWhen(() -> {
            check(helper, golem.isAlive() && golem.mode() == TinGolem.Mode.OFF, "the golem is " + golem.mode());
            check(helper, golem.home() == null, "the golem still has a home");
            check(helper, helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds()).isEmpty(), "breaking the dock dropped something");
        }));
    }

    private static void breakingGolemRemovesDock(GameTestHelper helper) {
        TinGolem golem = dock(helper, 4, 1, 4);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerLevel level = helper.getLevel();
        golem.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
        check(helper, golem.isAlive(), "one hit broke the statue");
        helper.runAfterDelay(4, () -> {
            golem.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
            check(helper, golem.isRemoved(), "two quick hits did not break the statue");
            check(helper, !(helper.getBlockState(at(4, 1, 4)).getBlock() instanceof DockBlock), "the dock outlived its golem");
            helper.assertItemEntityPresent(Content.TIN_GOLEM_ITEM.get());
            helper.succeed();
        });
    }

    private static void killingGolemRemovesDock(GameTestHelper helper) {
        TinGolem golem = dock(helper, 4, 1, 4);
        power(helper, 4, 1, 3);
        helper.runAfterDelay(60, () -> {
            ServerLevel level = helper.getLevel();
            golem.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
        });
        helper.runAfterDelay(62, () -> helper.succeedWhen(() -> {
            check(helper, !golem.isAlive(), "the golem survived");
            check(helper, !(helper.getBlockState(at(4, 1, 4)).getBlock() instanceof DockBlock), "the dock outlived its golem");
            helper.assertItemEntityPresent(Content.TIN_GOLEM_ITEM.get());
        }));
    }

    private static void twoGolemsShare(GameTestHelper helper) {
        TinChestBlockEntity a = chest(helper, 4, 1, 1, false, null);
        TinChestBlockEntity b = chest(helper, 4, 1, 13, false, null);
        for (int slot = 0; slot < 6; slot++) {
            a.setItem(slot, new ItemStack(Items.COPPER_INGOT, 64));
            b.setItem(slot, new ItemStack(Items.COPPER_INGOT, 64));
        }
        TinChestBlockEntity copper = chest(helper, 12, 1, 7, false, Items.COPPER_INGOT);
        dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        dock(helper, 1, 1, 13);
        power(helper, 1, 1, 14);
        helper.succeedWhen(() -> check(helper, count(copper, Items.COPPER_INGOT) == 768, "copper chest holds " + count(copper, Items.COPPER_INGOT) + " of 768"));
    }

    // ----- retrieval -----

    private static RetrievalBlockEntity retrieval(GameTestHelper helper, int x, int y, int z, ItemStack fuel) {
        BlockPos pos = at(x, y, z);
        helper.setBlock(pos, Content.RETRIEVAL.get());
        RetrievalBlockEntity retrieval = helper.getBlockEntity(pos, RetrievalBlockEntity.class);
        retrieval.setItem(RetrievalBlockEntity.FUEL, fuel);
        return retrieval;
    }

    private static void retrievalReadsOnlyWireless(GameTestHelper helper) {
        chest(helper, 3, 1, 3, true, null).setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        chest(helper, 6, 1, 3, true, Items.IRON_INGOT).setItem(5, new ItemStack(Items.IRON_INGOT, 7));
        chest(helper, 9, 1, 3, false, null).setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL, 2));
        helper.runAfterDelay(5, () -> {
            check(helper, retrieval.lit(), "a fuelled retrieval block is not running");
            check(helper, helper.getBlockState(at(1, 1, 1)).getValue(RetrievalBlock.LIT), "a running retrieval block does not look lit");
            List<TinChestBlockEntity> chests = retrieval.chests();
            check(helper, chests.size() == 2, "the retrieval block sees " + chests.size() + " chests, not the 2 wireless ones");
            for (TinChestBlockEntity chest : chests) check(helper, chest.wireless(), "the retrieval block sees a plain tin chest");
            helper.succeed();
        });
    }

    private static void retrievalFuel(GameTestHelper helper) {
        chest(helper, 3, 1, 3, true, null).setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, ItemStack.EMPTY);
        helper.runAfterDelay(5, () -> {
            check(helper, !retrieval.lit() && retrieval.chests().isEmpty(), "an unfuelled retrieval block reads chests");
            retrieval.setItem(RetrievalBlockEntity.FUEL, new ItemStack(Items.COAL, 2));
        });
        helper.runAfterDelay(10, () -> {
            check(helper, retrieval.lit() && retrieval.chests().size() == 1, "coal did not start the retrieval block");
            check(helper, retrieval.getItem(RetrievalBlockEntity.FUEL).getCount() == 1, "the retrieval block did not burn exactly one coal");
            int hour = Config.COAL_MINUTES.get() * 1200;
            check(helper, retrieval.burnTotal() == hour && retrieval.burn() > hour - 20, "one coal burns " + retrieval.burnTotal() + " ticks");
            check(helper, RetrievalBlockEntity.fuelTicks(new ItemStack(Items.COAL_BLOCK)) == hour * 10, "a coal block is not ten coal");
            check(helper, RetrievalBlockEntity.fuelTicks(new ItemStack(Items.CHARCOAL)) == 0, "charcoal burns");
            helper.succeed();
        });
    }

    private static void retrievalRange(GameTestHelper helper) {
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        check(helper, retrieval.range() == 16, "base reach is " + retrieval.range());
        int[] expected = {32, 48, 64};
        Item[] cards = {Content.RANGE_CARD_1.get(), Content.RANGE_CARD_2.get(), Content.RANGE_CARD_3.get()};
        for (int tier = 0; tier < 3; tier++) {
            retrieval.setItem(RetrievalBlockEntity.CARD, new ItemStack(cards[tier]));
            check(helper, retrieval.range() == expected[tier], "tier " + (tier + 1) + " reach is " + retrieval.range());
        }
        // A wireless chest 20 blocks off is out of reach bare and in reach with a card.
        retrieval.setItem(RetrievalBlockEntity.CARD, ItemStack.EMPTY);
        ServerLevel level = helper.getLevel();
        BlockPos far = helper.absolutePos(at(1, 1, 1)).offset(0, 20, 0);
        level.setBlockAndUpdate(far, Content.WIRELESS_TIN_CHEST.get().defaultBlockState());
        helper.runAfterDelay(5, () -> {
            check(helper, retrieval.chests().isEmpty(), "a chest 20 blocks away is in reach of a bare retrieval block");
            retrieval.setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_1.get()));
            check(helper, retrieval.chests().size() == 1, "a chest 20 blocks away is out of reach with a tier I card");
            level.removeBlock(far, false);
            check(helper, retrieval.chests().isEmpty(), "a broken chest is still listed");
            helper.succeed();
        });
    }

    private static void retrievalTakes(GameTestHelper helper) {
        TinChestBlockEntity near = chest(helper, 3, 1, 1, true, null);
        TinChestBlockEntity far = chest(helper, 9, 1, 1, true, null);
        near.setItem(0, new ItemStack(Items.IRON_INGOT, 40));
        far.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        far.setItem(1, new ItemStack(Items.ENDER_PEARL, 5));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        helper.runAfterDelay(5, () -> {
            RetrievalMenu menu = new RetrievalMenu(1, player.getInventory(), retrieval);
            menu.take(player, new ItemStack(Items.IRON_INGOT), RetrievalMenu.LEFT);
            check(helper, menu.getCarried().is(Items.IRON_INGOT) && menu.getCarried().getCount() == 64, "a left click picked up " + menu.getCarried());
            check(helper, count(near, Items.IRON_INGOT) == 0 && count(far, Items.IRON_INGOT) == 40, "items were not taken from the nearest chest first");
            menu.setCarried(ItemStack.EMPTY);
            menu.take(player, new ItemStack(Items.ENDER_PEARL), RetrievalMenu.RIGHT);
            check(helper, menu.getCarried().getCount() == 3, "a right click on 5 pearls picked up " + menu.getCarried().getCount());
            menu.setCarried(ItemStack.EMPTY);
            menu.take(player, new ItemStack(Items.IRON_INGOT), RetrievalMenu.SHIFT);
            check(helper, player.getInventory().countItem(Items.IRON_INGOT) == 40, "a shift click moved " + player.getInventory().countItem(Items.IRON_INGOT) + " iron");
            check(helper, count(far, Items.IRON_INGOT) == 0, "the far chest still holds iron");
            menu.take(player, new ItemStack(Items.DIAMOND), RetrievalMenu.LEFT);
            check(helper, menu.getCarried().isEmpty(), "an item no chest holds was handed out");
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    private static void retrievalHopperRules(GameTestHelper helper) {
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, ItemStack.EMPTY);
        for (Direction side : Direction.values()) {
            for (int slot : retrieval.getSlotsForFace(side)) {
                check(helper, retrieval.canPlaceItemThroughFace(slot, new ItemStack(Items.COAL), side), "coal cannot be piped in from " + side);
                check(helper, retrieval.canPlaceItemThroughFace(slot, new ItemStack(Items.COAL_BLOCK), side), "coal blocks cannot be piped in from " + side);
                check(helper, !retrieval.canPlaceItemThroughFace(slot, new ItemStack(Items.CHARCOAL), side), "charcoal can be piped in from " + side);
                check(helper, !retrieval.canPlaceItemThroughFace(slot, new ItemStack(Items.IRON_INGOT), side), "iron can be piped in from " + side);
                check(helper, !retrieval.canTakeItemThroughFace(slot, new ItemStack(Items.COAL), side), "fuel can be piped out from " + side);
            }
        }
        // What other mods get is the fuel slot alone, with or without a side, so nothing can pull the range card out.
        retrieval.setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_1.get()));
        ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, retrieval.getBlockPos(), null);
        check(helper, items != null && items.size() == 1, "other mods see more of the retrieval block than its fuel slot");
        try (Transaction transaction = Transaction.openRoot()) {
            check(helper, items.insert(0, ItemResource.of(Items.IRON_INGOT), 1, transaction) == 0, "another mod can put iron in the fuel slot");
            check(helper, items.insert(0, ItemResource.of(Items.COAL), 3, transaction) == 3, "another mod cannot fuel the retrieval block");
            check(helper, items.extract(0, ItemResource.of(Items.COAL), 1, transaction) == 0, "another mod can take the fuel out");
            transaction.commit();
        }
        check(helper, retrieval.getItem(RetrievalBlockEntity.FUEL).getCount() == 3, "fuel from another mod did not arrive");
        helper.succeed();
    }

    private static void recipesLoad(GameTestHelper helper) {
        var recipes = helper.getLevel().recipeAccess();
        for (String name : List.of("tin_chest", "wireless_tin_chest", "wireless_tin_chest_from_tin_chest", "tin_golem", "retrieval_block",
                "range_card_tier_1", "range_card_tier_2", "range_card_tier_3")) {
            check(helper, recipes.byKey(ResourceKey.create(Registries.RECIPE, TinGolems.id(name))).isPresent(), "recipe " + name + " did not load");
        }
        helper.succeed();
    }

    // ----- audit of 2026-12-19 -----

    /** A sneaking right-click on a chest's front, sent the way the game sends it, so every mod's listener hears it. */
    private static PlayerInteractEvent.RightClickBlock busClick(GameTestHelper helper, Player player, BlockPos relative, double across, double up) {
        BlockPos pos = helper.absolutePos(relative);
        BlockState state = helper.getLevel().getBlockState(pos);
        Direction facing = state.getValue(ChestBlock.FACING), right = facing.getCounterClockWise();
        Vec3 centre = Vec3.atCenterOf(pos);
        Vec3 hit = new Vec3(centre.x + facing.getStepX() * 0.5 + right.getStepX() * (across / 16 - 0.5), pos.getY() + up / 16,
                centre.z + facing.getStepZ() * 0.5 + right.getStepZ() * (across / 16 - 0.5));
        return CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, new BlockHitResult(hit, facing, pos, false));
    }

    /** A connected player in the test world, in the given game mode (the game's own mock is always in creative). */
    private static ServerPlayer mockServerPlayer(GameTestHelper helper, GameType mode) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-mock-player"), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public GameType gameMode() {
                return mode;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static BlockHitResult frameHit(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        Direction facing = helper.getLevel().getBlockState(pos).getValue(ChestBlock.FACING);
        Vec3 centre = Vec3.atCenterOf(pos);
        return new BlockHitResult(new Vec3(centre.x + facing.getStepX() * 0.5, pos.getY() + 5 / 16.0, centre.z + facing.getStepZ() * 0.5), facing, pos, false);
    }

    private static void trust(GameTestHelper helper, UUID owner, UUID guest, boolean trust) {
        try {
            Class.forName("dominion.api.DominionApi").getMethod("testTrust", Object.class, UUID.class, UUID.class, boolean.class).invoke(null, helper, owner, guest, trust);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A land protection mod that hears the click first can refuse it two ways: cancel it, or deny the use of the block.
     * Either way the label stays as it was.
     */
    private static void labelClickRespectsOtherMods(GameTestHelper helper) {
        TinChestBlockEntity chest = chest(helper, 1, 1, 1, false, Items.DIAMOND);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 3));
        Consumer<PlayerInteractEvent.RightClickBlock> deny = event -> {
            if (event.getEntity() == player) event.setUseBlock(TriState.FALSE);
        };
        Consumer<PlayerInteractEvent.RightClickBlock> cancel = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        for (Consumer<PlayerInteractEvent.RightClickBlock> rule : List.of(deny, cancel)) {
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickBlock.class, rule);
            try {
                busClick(helper, player, at(1, 1, 1), 8, 5);
            } finally {
                NeoForge.EVENT_BUS.unregister(rule);
            }
            check(helper, chest.label().is(Items.DIAMOND), "a click another mod refused changed the label");
            check(helper, player.getMainHandItem().getCount() == 3 && player.getInventory().countItem(Items.DIAMOND) == 0, "a refused click moved items");
        }
        // With nobody objecting, the same click through the same door works.
        check(helper, busClick(helper, player, at(1, 1, 1), 8, 5).isCanceled() && chest.label().is(Items.EMERALD), "an ordinary click on the frame did not label");
        helper.succeed();
    }

    private static void spectatorsCannotTakeOrLabel(GameTestHelper helper) {
        TinChestBlockEntity chest = chest(helper, 3, 1, 1, true, Items.DIAMOND);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        ServerPlayer ghost = mockServerPlayer(helper, GameType.SPECTATOR);
        ghost.snapTo(helper.absoluteVec(new Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        ghost.setShiftKeyDown(true);
        ghost.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
        busClick(helper, ghost, at(3, 1, 1), 8, 5);
        check(helper, chest.label().is(Items.DIAMOND), "a spectator relabeled a chest");
        ghost.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.runAfterDelay(5, () -> {
            RetrievalMenu menu = new RetrievalMenu(1, ghost.getInventory(), retrieval);
            ghost.containerMenu = menu;
            menu.take(ghost, new ItemStack(Items.IRON_INGOT), RetrievalMenu.SHIFT);
            check(helper, count(chest, Items.IRON_INGOT) == 10 && ghost.getInventory().countItem(Items.IRON_INGOT) == 0, "a spectator took items from the retrieval block");
            helper.succeed();
        });
    }

    /** What Dominion's API might look like one day: a version this Tin Golems has never heard of. */
    public static final class FutureDominion {
        public static final int VERSION = 99;
    }

    /** Meeting a Dominion it doesn't understand, Tin Golems uses nothing in the overworld, so no network is opened by mistake. */
    private static void unknownDominionUsesNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(at(1, 1, 1)), b = helper.absolutePos(at(2, 1, 1));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        boolean before = Domain.sameDomain(level, a, b);
        Domain.lookFor(FutureDominion.class.getName());
        try {
            check(helper, !Domain.present(), "an unknown Dominion counts as understood");
            check(helper, Domain.applies(level) && Domain.owner(level, a).isEmpty(), "an unknown Dominion is treated as absent");
            check(helper, !Domain.sameDomain(level, a, b), "chests are used although Dominion can't be asked");
            check(helper, !Domain.mayUse(level, a, player) && !Domain.mayBreak(level, a, player), "players are let through although Dominion can't be asked");
        } finally {
            Domain.lookFor(null);
        }
        check(helper, Domain.sameDomain(level, a, b) == before, "the real answer did not come back");
        helper.succeed();
    }

    /** Dominion's API as it was before Dec 19 2026: claim rules in every overworld, and no mayUse. */
    public static final class OldDominion {
        public static final int VERSION = 1;

        public static boolean rulesApply(LevelAccessor level) {
            return true;
        }

        public static Optional<UUID> ownerAt(LevelAccessor level, BlockPos pos) {
            return Optional.empty();
        }
    }

    /** Where that Dominion keeps its session: null in a world that isn't a Dominion world. */
    public static final class OldDominionWorld {
        static volatile @Nullable Object session;

        public static @Nullable Object session() {
            return session;
        }
    }

    /**
     * With an old Dominion installed, a world that isn't a Dominion world works as if Dominion weren't there, instead
     * of being wilderness everywhere, where golems and retrieval blocks use nothing. In a Dominion world its rules hold.
     */
    private static void oldDominionLeavesOtherWorldsAlone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(at(1, 1, 1)), b = helper.absolutePos(at(2, 1, 1));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        boolean before = Domain.sameDomain(level, a, b);
        Domain.lookFor(OldDominion.class.getName(), OldDominionWorld.class.getName());
        try {
            OldDominionWorld.session = null;
            check(helper, Domain.present(), "an old Dominion is not understood");
            check(helper, !Domain.applies(level), "claim rules apply in a world that isn't a Dominion world");
            check(helper, Domain.sameDomain(level, a, b) && Domain.sameLand(level, a, b), "chests are not used in a world that isn't a Dominion world");
            check(helper, Domain.mayUse(level, a, player) && Domain.mayBreak(level, a, player), "players are refused in a world that isn't a Dominion world");
            OldDominionWorld.session = new Object();
            check(helper, Domain.applies(level), "claim rules don't apply in an old Dominion's own world");
            check(helper, !Domain.sameDomain(level, a, b), "chests in the wilderness of a Dominion world are used");
            // An old Dominion without that class at all: its own answer stands.
            Domain.lookFor(OldDominion.class.getName(), "no.such.Class");
            check(helper, Domain.applies(level) && !Domain.sameDomain(level, a, b), "an old Dominion that can't be asked about its world is treated as absent");
        } finally {
            OldDominionWorld.session = null;
            Domain.lookFor(null);
        }
        check(helper, Domain.sameDomain(level, a, b) == before, "the real answer did not come back");
        helper.succeed();
    }

    /** What is saved for Range Card IV matches the chest at the moment of saving, not when its chunk loaded. */
    private static void wirelessIndexIsCurrentWhenSaved(GameTestHelper helper) {
        TinChestBlockEntity chest = chest(helper, 1, 1, 1, true, null);
        ServerLevel level = helper.getLevel();
        chest.setItem(4, new ItemStack(Items.AMETHYST_SHARD, 21));
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = WirelessIndex.CODEC.encodeStart(ops, WirelessIndex.of(level)).getOrThrow();
        WirelessIndex read = WirelessIndex.CODEC.parse(ops, saved).getOrThrow();
        int found = 0;
        for (WirelessIndex.Entry entry : read.all())
            if (entry.pos().equals(chest.getBlockPos())) for (ItemStack stack : entry.items()) if (stack.is(Items.AMETHYST_SHARD)) found += stack.getCount();
        check(helper, found == 21, "the saved index has " + found + " of the 21 shards put in since the chest loaded");
        helper.succeed();
    }

    /** A note that an earlier dock on this spot lost its golem must not take a new dock with it. */
    private static void newDockIsNotAnOrphan(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        DockOrphans.of(level).add(helper.absolutePos(at(3, 1, 3)));
        TinGolem golem = dock(helper, 3, 1, 3);
        helper.runAfterDelay(20, () -> {
            helper.assertBlockPresent(Content.DOCK.get(), at(3, 1, 3));
            check(helper, golem.isAlive(), "the golem went with its dock");
            helper.succeed();
        });
    }

    /**
     * A screen left open while the land under the block passes to someone else closes. It must never list or hand out
     * the next owner's chests.
     */
    private static void retrievalClosesWhenLandChangesHands(GameTestHelper helper) {
        ServerPlayer me = mockServerPlayer(helper, GameType.SURVIVAL);
        me.snapTo(helper.absoluteVec(new Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        claim(helper, -20, -20, 30, 30, me.getUUID());
        TinChestBlockEntity chest = chest(helper, 3, 1, 1, true, null);
        chest.setItem(0, new ItemStack(Items.EMERALD, 64));
        chest.setItem(1, new ItemStack(Items.EMERALD, 64));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        helper.runAfterDelay(5, () -> {
            RetrievalMenu menu = new RetrievalMenu(1, me.getInventory(), retrieval);
            me.containerMenu = menu;
            menu.take(me, new ItemStack(Items.EMERALD), RetrievalMenu.SHIFT);
            check(helper, count(chest, Items.EMERALD) == 64, "on my own land a take left " + count(chest, Items.EMERALD) + " emeralds");
            // The land, chest and all, is now my neighbour's. The next list would be theirs.
            release(helper);
            claim(helper, -20, -20, 30, 30, NEIGHBOUR);
            menu.broadcastChanges();
            check(helper, me.containerMenu != menu, "the screen stayed open after the land changed hands");
            check(helper, menu.entries().size() <= 1 && count(chest, Items.EMERALD) == 64, "the new owner's chests were listed or touched");
            // And a click that arrives before the next tick closes it too, taking nothing.
            release(helper);
            claim(helper, -20, -20, 30, 30, me.getUUID());
            RetrievalMenu again = new RetrievalMenu(2, me.getInventory(), retrieval);
            me.containerMenu = again;
            release(helper);
            claim(helper, -20, -20, 30, 30, NEIGHBOUR);
            again.take(me, new ItemStack(Items.EMERALD), RetrievalMenu.SHIFT);
            check(helper, count(chest, Items.EMERALD) == 64, "emeralds were taken from the new owner's chest");
            check(helper, me.containerMenu != again, "a take after the land changed hands left the screen open");
            release(helper);
            helper.succeed();
        });
    }

    /** An ally can use my retrieval block until I stop trusting them, also with the screen already open. */
    private static void retrievalClosesWhenTrustIsWithdrawn(GameTestHelper helper) {
        ServerPlayer ally = mockServerPlayer(helper, GameType.SURVIVAL);
        ally.snapTo(helper.absoluteVec(new Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        UUID owner = UUID.randomUUID(); // not ME: with Range Card IV, another test's block would count this chest as its own
        claim(helper, -20, -20, 30, 30, owner);
        trust(helper, owner, ally.getUUID(), true);
        TinChestBlockEntity chest = chest(helper, 3, 1, 1, true, null);
        chest.setItem(0, new ItemStack(Items.EMERALD, 64));
        chest.setItem(1, new ItemStack(Items.EMERALD, 64));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        helper.runAfterDelay(5, () -> {
            RetrievalMenu menu = new RetrievalMenu(1, ally.getInventory(), retrieval);
            ally.containerMenu = menu;
            menu.take(ally, new ItemStack(Items.EMERALD), RetrievalMenu.SHIFT);
            check(helper, count(chest, Items.EMERALD) == 64, "a trusted ally could not take");
            trust(helper, owner, ally.getUUID(), false);
            menu.take(ally, new ItemStack(Items.EMERALD), RetrievalMenu.SHIFT);
            check(helper, count(chest, Items.EMERALD) == 64, "emeralds were taken after trust was withdrawn");
            check(helper, ally.containerMenu != menu, "the screen stayed open after trust was withdrawn");
            release(helper);
            helper.succeed();
        });
    }

    /** On claimed land only the owner and those they trust can label or unlabel a chest, whatever they hold. */
    private static void strangersCannotLabel(GameTestHelper helper) {
        claim(helper, -20, -20, 30, 30, ME);
        TinChestBlockEntity chest = chest(helper, 1, 1, 1, false, Items.DIAMOND);
        ServerLevel level = helper.getLevel();
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        stranger.setShiftKeyDown(true);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 3));
        busClick(helper, stranger, at(1, 1, 1), 8, 5);
        check(helper, chest.label().is(Items.DIAMOND), "a stranger relabeled a chest on claimed land");
        check(helper, stranger.getMainHandItem().getCount() == 3 && stranger.getInventory().countItem(Items.DIAMOND) == 0, "a stranger's refused click moved items");
        stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        chest.getBlockState().useWithoutItem(level, stranger, frameHit(helper, at(1, 1, 1)));
        check(helper, chest.label().is(Items.DIAMOND) && stranger.getInventory().countItem(Items.DIAMOND) == 0, "a stranger took the label off a chest on claimed land");

        trust(helper, ME, stranger.getUUID(), true);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 3));
        busClick(helper, stranger, at(1, 1, 1), 8, 5);
        check(helper, chest.label().is(Items.EMERALD) && stranger.getInventory().countItem(Items.DIAMOND) == 1, "a trusted player could not relabel");
        release(helper);
        helper.succeed();
    }

    /**
     * My land ends at x = 8. The only open side of my iron chest faces my neighbour's land, and the dock is two blocks
     * from the border. The golem neither stands there to fill the chest nor strolls across: off my land it, and what it
     * carries, would be my neighbour's to take.
     */
    private static void golemKeepsItsFeetOnItsLand(GameTestHelper helper) {
        claim(helper, -20, -20, 8, 30, ME);
        claim(helper, 9, -20, 30, 30, NEIGHBOUR);
        TinChestBlockEntity drop = chest(helper, 4, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        TinChestBlockEntity iron = chest(helper, 8, 1, 5, false, Items.IRON_INGOT);
        for (int y = 1; y <= 2; y++) {
            helper.setBlock(at(7, y, 5), Blocks.STONE);
            helper.setBlock(at(8, y, 4), Blocks.STONE);
            helper.setBlock(at(8, y, 6), Blocks.STONE);
        }
        TinGolem golem = dock(helper, 6, 1, 1);
        power(helper, 6, 1, 0);
        ServerLevel level = helper.getLevel();
        long start = helper.getTick();
        helper.onEachTick(() -> {
            check(helper, Domain.owner(level, golem.blockPosition()).equals(Optional.of(ME)), "the golem left its land: " + golem.blockPosition() + " " + golem.describeJob());
            check(helper, count(iron, Items.IRON_INGOT) == 0, "the golem filled a chest it can only reach from my neighbour's land");
        });
        helper.succeedWhen(() -> {
            check(helper, helper.getTick() - start > 700, "giving the golem time to wander off");
            release(helper);
        });
    }

    /**
     * A switched-off golem on claimed land is only its owner's to knock loose, by any kind of hit, and a golem's cargo
     * is only theirs and their allies' to ask for.
     */
    private static void strangersCannotBreakStatue(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL), stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        claim(helper, -20, -20, 30, 30, owner.getUUID());
        TinGolem golem = dock(helper, 3, 1, 3);
        ServerLevel level = helper.getLevel();
        golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_INGOT, 32));
        check(helper, golem.mobInteract(stranger, InteractionHand.MAIN_HAND) != InteractionResult.SUCCESS && golem.hasCargo(), "a stranger was handed the golem's cargo");
        for (int hit = 0; hit < 2; hit++) golem.hurtServer(level, level.damageSources().playerAttack(stranger), 1);
        check(helper, golem.isAlive(), "a stranger knocked a statue loose on claimed land");
        helper.assertBlockPresent(Content.DOCK.get(), at(3, 1, 3));
        check(helper, golem.mobInteract(owner, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS && !golem.hasCargo(), "the owner was not handed the cargo");
        for (int hit = 0; hit < 2; hit++) golem.hurtServer(level, level.damageSources().playerAttack(owner), 1);
        check(helper, !golem.isAlive(), "the owner could not knock their own statue loose");
        release(helper);
        helper.succeed();
    }

    // ----- with Dominion -----

    private static final UUID ME = new UUID(0, 1);
    private static final UUID NEIGHBOUR = new UUID(0, 2);

    /** The stand-in Dominion API's hook for claiming land (development runs only); null when it isn't there. */
    private static Method claimHook() {
        try {
            return Class.forName("dominion.api.DominionApi").getMethod("testClaim", Object.class, ServerLevel.class, BlockPos.class, BlockPos.class, UUID.class, int.class);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** Claims world columns from {@code a} to {@code b} for {@code owner}, for the rest of this test. */
    private static void claimAbsolute(GameTestHelper helper, BlockPos a, BlockPos b, UUID owner) {
        try {
            claimHook().invoke(null, helper, helper.getLevel(), new BlockPos(Math.min(a.getX(), b.getX()), -64, Math.min(a.getZ(), b.getZ())),
                    new BlockPos(Math.max(a.getX(), b.getX()), 319, Math.max(a.getZ(), b.getZ())), owner, 1300);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Claims the columns from (x1, z1) to (x2, z2), in test floor coordinates, for {@code owner}. */
    private static void claim(GameTestHelper helper, int x1, int z1, int x2, int z2, UUID owner) {
        claimAbsolute(helper, helper.absolutePos(at(x1, 0, z1)), helper.absolutePos(at(x2, 0, z2)), owner);
    }

    /** Lets this test's land go again. */
    private static void release(GameTestHelper helper) {
        try {
            Class.forName("dominion.api.DominionApi").getMethod("testRelease", Object.class).invoke(null, helper);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * My golem's land ends at x = 8 and my neighbour's begins at x = 9. Their chests are labeled for what mine carries,
     * and one of theirs holds gold a chest of mine is labeled for: the golem must use none of them.
     */
    private static void golemKeepsToItsLand(GameTestHelper helper) {
        claim(helper, -20, -20, 8, 30, ME);
        claim(helper, 9, -20, 30, 30, NEIGHBOUR);
        TinChestBlockEntity drop = chest(helper, 5, 1, 1, false, null);
        drop.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        drop.setItem(1, new ItemStack(Items.DIRT, 16));
        TinChestBlockEntity iron = chest(helper, 3, 1, 8, false, Items.IRON_INGOT);
        TinChestBlockEntity gold = chest(helper, 1, 1, 8, false, Items.GOLD_INGOT);
        TinChestBlockEntity theirIron = chest(helper, 10, 1, 3, false, Items.IRON_INGOT);
        TinChestBlockEntity theirDirt = chest(helper, 12, 1, 8, true, Items.DIRT);
        TinChestBlockEntity theirDrop = chest(helper, 13, 1, 1, false, null);
        theirDrop.setItem(0, new ItemStack(Items.GOLD_INGOT, 10));
        TinGolem golem = dock(helper, 1, 1, 1);
        power(helper, 1, 1, 0);
        long start = helper.getTick();
        helper.onEachTick(() -> {
            check(helper, count(theirIron, Items.IRON_INGOT) == 0, "iron went into a chest on my neighbour's land");
            check(helper, count(theirDirt, Items.DIRT) == 0, "dirt went into a chest on my neighbour's land");
            check(helper, count(theirDrop, Items.GOLD_INGOT) == 10, "the golem took gold from my neighbour's chest");
        });
        helper.succeedWhen(() -> {
            check(helper, count(iron, Items.IRON_INGOT) == 64, "my iron chest holds " + count(iron, Items.IRON_INGOT) + " iron");
            check(helper, !golem.hasCargo(), "the golem is still carrying something");
            check(helper, helper.getTick() - start > 300, "giving the golem time to make a mistake");
            check(helper, count(drop, Items.DIRT) == 16 && count(gold, Items.GOLD_INGOT) == 0, "dirt left or gold arrived");
            release(helper);
        });
    }

    /** A retrieval block on my land lists only my wireless chests: not my neighbour's, nor one in the wilderness. */
    private static void retrievalKeepsToItsLand(GameTestHelper helper) {
        claim(helper, -20, -20, 5, 5, ME);
        claim(helper, 6, -20, 30, 5, NEIGHBOUR);
        TinChestBlockEntity mine = chest(helper, 3, 1, 3, true, null);
        mine.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        TinChestBlockEntity theirs = chest(helper, 9, 1, 3, true, null);
        theirs.setItem(0, new ItemStack(Items.DIAMOND, 10));
        TinChestBlockEntity wild = chest(helper, 3, 1, 9, true, null);
        wild.setItem(0, new ItemStack(Items.EMERALD, 10));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL));
        retrieval.setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_3.get()));
        RetrievalBlockEntity theirRetrieval = retrieval(helper, 11, 1, 1, new ItemStack(Items.COAL));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        helper.runAfterDelay(5, () -> {
            List<TinChestBlockEntity> chests = retrieval.chests();
            check(helper, chests.size() == 1 && chests.getFirst() == mine, "my retrieval block lists " + chests.size() + " chests, not just mine");
            List<TinChestBlockEntity> theirChests = theirRetrieval.chests();
            check(helper, theirChests.size() == 1 && theirChests.getFirst() == theirs, "my neighbour's retrieval block lists " + theirChests.size() + " chests, not just theirs");
            RetrievalMenu menu = new RetrievalMenu(1, player.getInventory(), retrieval);
            menu.take(player, new ItemStack(Items.DIAMOND), RetrievalMenu.LEFT);
            check(helper, menu.getCarried().isEmpty() && count(theirs, Items.DIAMOND) == 10, "my retrieval block handed out my neighbour's diamonds");
            menu.take(player, new ItemStack(Items.EMERALD), RetrievalMenu.LEFT);
            check(helper, menu.getCarried().isEmpty() && count(wild, Items.EMERALD) == 10, "my retrieval block handed out emeralds from the wilderness");
            helper.getLevel().getServer().getPlayerList().remove(player);
            release(helper);
            helper.succeed();
        });
    }

    /**
     * Range Card IV lists every wireless chest on my land, outposts far away included, and burns coal 1.5 times as
     * fast. Once the outpost's chunk unloads, its chest is still listed as last seen, and taking from it loads it.
     */
    private static void cardFourReachesOutposts(GameTestHelper helper) {
        claim(helper, -20, -20, 10, 10, ME);
        TinChestBlockEntity home = chest(helper, 3, 1, 3, true, null);
        home.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        chest(helper, 20, 1, 3, true, null).setItem(0, new ItemStack(Items.EMERALD, 3)); // wilderness, in reach of card III
        ServerLevel level = helper.getLevel();
        BlockPos far = helper.absolutePos(at(1, 1, 1)).offset(3000, 0, 0);
        claimAbsolute(helper, far.offset(-8, 0, -8), far.offset(8, 0, 8), ME);
        level.setBlockAndUpdate(far.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(far, Content.WIRELESS_TIN_CHEST.get().defaultBlockState());
        ((TinChestBlockEntity) level.getBlockEntity(far)).setItem(0, new ItemStack(Items.ENDER_PEARL, 16));
        ((TinChestBlockEntity) level.getBlockEntity(far)).setItem(1, new ItemStack(Items.ENDER_PEARL, 4));
        RetrievalBlockEntity retrieval = retrieval(helper, 1, 1, 1, new ItemStack(Items.COAL, 2));
        retrieval.setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_4.get()));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        trust(helper, ME, player.getUUID(), true); // an ally: only they and I can use my retrieval block
        player.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(MARGIN + 1.5, 1, MARGIN + 2.5)));
        helper.runAfterDelay(5, () -> {
            check(helper, retrieval.range() == RetrievalBlockEntity.DOMAIN, "card IV reach is " + retrieval.range());
            int hour = Config.COAL_MINUTES.get() * 1200;
            check(helper, retrieval.burnTotal() == Math.round(hour / RetrievalBlockEntity.DOMAIN_BURN), "with card IV one coal burns " + retrieval.burnTotal() + " ticks");
            List<TinChestBlockEntity> chests = retrieval.chests();
            check(helper, chests.contains(home), "card IV does not list the chest at home");
            check(helper, chests.stream().noneMatch(c -> c.getItem(0).is(Items.EMERALD)), "card IV lists a chest in the wilderness");
        });
        // Wait for the outpost's chunk to unload (nothing keeps it loaded), then look and take once.
        boolean[] done = {false};
        helper.onEachTick(() -> {
            if (done[0] || helper.getTick() <= 5 || level.isLoaded(far)) return;
            done[0] = true;
            var remote = retrieval.remoteChests();
            check(helper, remote.size() == 1 && remote.getFirst().pos().equals(far), "card IV lists " + remote.size() + " unloaded chests");
            int seen = remote.getFirst().items().stream().filter(s -> s.is(Items.ENDER_PEARL)).mapToInt(ItemStack::getCount).sum();
            check(helper, seen == 20, "the outpost chest was last seen holding " + seen + " pearls");
            RetrievalMenu menu = new RetrievalMenu(1, player.getInventory(), retrieval);
            menu.take(player, new ItemStack(Items.ENDER_PEARL), RetrievalMenu.LEFT);
            check(helper, menu.getCarried().is(Items.ENDER_PEARL) && menu.getCarried().getCount() == 16, "taking from the outpost picked up " + menu.getCarried());
            check(helper, level.getBlockEntity(far) instanceof TinChestBlockEntity c && count(c, Items.ENDER_PEARL) == 4, "the outpost chest did not give up its pearls");
            helper.getLevel().getServer().getPlayerList().remove(player);
            release(helper);
            helper.succeed();
        });
    }

    /** The body of every test, by name. */
    private static final Map<String, Consumer<GameTestHelper>> BODIES = new HashMap<>();

    /**
     * A game test that runs a plain Java function. In a development run the server sends its tests to the client like
     * any other registry, so this has to survive the trip: the name travels, and the function is looked up again.
     */
    static final class Instance extends GameTestInstance {
        static final MapCodec<Instance> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(test -> test.name), TestData.CODEC.forGetter(test -> test.info()))
                .apply(instance, (name, data) -> new Instance(data, name, BODIES.getOrDefault(name, GameTestHelper::succeed))));

        private final String name;
        private final Consumer<GameTestHelper> body;

        Instance(TestData<Holder<TestEnvironmentDefinition<?>>> data, String name, Consumer<GameTestHelper> body) {
            super(data);
            this.name = name;
            this.body = body;
        }

        @Override
        public void run(GameTestHelper helper) {
            body.accept(helper);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return CODEC;
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("Tin Golems: " + name);
        }
    }
}
