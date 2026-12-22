package tingolems.dev;

import com.mojang.logging.LogUtils;
import tingolems.Content;
import tingolems.TinGolems;
import tingolems.chest.TinChestBlockEntity;
import tingolems.golem.DockBlock;
import tingolems.golem.TinGolem;
import tingolems.retrieval.RetrievalBlock;
import tingolems.retrieval.RetrievalBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/**
 * A scripted tour that photographs everything the mod draws: {@code ./gradlew runShowcase} makes a fresh flat world,
 * builds a scene for each subject, saves pictures to {@code run/screenshots} and quits. It only runs when the
 * {@code tingolems.showcase} system property is set, and it is not part of the released jar.
 */
@EventBusSubscriber(modid = TinGolems.MOD_ID, value = Dist.CLIENT)
public final class Showcase {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ON = Boolean.getBoolean("tingolems.showcase");
    /** The first layer of air above a flat world's grass. */
    private static final int G = -60;

    private record Step(Runnable action, int ticksAfter) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static int stage, wait, index;
    private static TinGolem star;

    private Showcase() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ON) return;
        Minecraft mc = Minecraft.getInstance();
        if (stage == 0) {
            if (mc.level != null || mc.gui.overlay() != null || mc.gui.screen() == null || ++wait < 40) return;
            mc.options.pauseOnLostFocus = false;
            mc.options.onboardAccessibility = false;
            mc.options.renderDistance().set(6);
            mc.getTutorial().setStep(TutorialSteps.NONE);
            LevelSettings settings = new LevelSettings("showcase", GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("showcase-" + System.currentTimeMillis(), settings, new WorldOptions(0, false, false),
                    registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), null);
            stage = 1;
            wait = 0;
        } else if (stage == 1) {
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || ++wait < 100) return;
            script();
            stage = 2;
            wait = 0;
        } else if (wait-- <= 0) {
            if (index >= STEPS.size()) {
                mc.stop();
                return;
            }
            Step step = STEPS.get(index++);
            step.action().run();
            wait = step.ticksAfter();
        }
    }

    // ----- the tour -----

    private static void script() {
        server(20, s -> {
            for (String command : List.of("gamemode spectator @a", "difficulty peaceful", "gamerule advance_time false", "gamerule advance_weather false",
                    "gamerule spawn_mobs false", "weather clear", "time set noon")) command(s, command);
        });
        client(0, () -> Minecraft.getInstance().gui.hud.toggle());
        chests();
        statues();
        work();
        retrieval();
        screens();
    }

    private static void chests() {
        look(40, 9.5, G + 1.8, 10.5, 9.5, G + 0.8, 0);
        server(30, s -> {
            ServerLevel level = s.overworld();
            fill(level, -1, G, -1, 20, G + 2, -1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            BlockState facing = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
            level.setBlockAndUpdate(new BlockPos(0, G, 0), facing);
            level.setBlockAndUpdate(new BlockPos(2, G, 0), Blocks.COPPER_CHEST.weathering().unaffected().defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
            chest(level, 4, G, 0, false, ChestType.SINGLE, null);
            chest(level, 6, G, 0, false, ChestType.SINGLE, Items.DIAMOND);
            chest(level, 6, G + 1, 0, false, ChestType.SINGLE, Items.EMERALD);
            chest(level, 8, G, 0, false, ChestType.SINGLE, Items.COBBLESTONE);
            // Dark items, which are the hardest to make out in the frame.
            chest(level, 4, G + 1, 0, false, ChestType.SINGLE, Items.OBSIDIAN);
            chest(level, 8, G + 1, 0, false, ChestType.SINGLE, Items.COAL);
            chest(level, 11, G, 0, false, ChestType.LEFT, null);
            chest(level, 10, G, 0, false, ChestType.RIGHT, Items.REDSTONE);
            chest(level, 13, G, 0, true, ChestType.SINGLE, Items.IRON_INGOT);
            chest(level, 13, G + 1, 0, true, ChestType.SINGLE, null);
            chest(level, 16, G, 0, true, ChestType.LEFT, null);
            chest(level, 15, G, 0, true, ChestType.RIGHT, Items.OAK_LOG);
            chest(level, 19, G, 0, false, ChestType.LEFT, null);
            chest(level, 18, G, 0, false, ChestType.RIGHT, null);
        });
        shot("chests_1_row");
        look(8, 4.5, G + 1.4, 5.5, 4.5, G + 0.7, 0);
        shot("chests_2_left");
        look(8, 14.5, G + 1.4, 6, 14.5, G + 0.7, 0);
        shot("chests_3_right");
        look(8, 6.5, G + 1.2, 2.6, 6.5, G + 0.9, 0);
        shot("chests_4_labeled_close");
        look(8, 11, G + 1.0, 2.8, 11, G + 0.5, 0);
        shot("chests_5_pair_close");
        look(8, 14, G + 1.2, 3.0, 14.5, G + 0.8, 0);
        shot("chests_6_wireless_close");
        look(8, 6.5, G + 1.3, 3.4, 6.5, G + 1.0, 0);
        shot("chests_4b_dark_labels");
        look(8, 5.2, G + 1.5, 2.2, 9, G + 0.4, 0.4);
        shot("chests_7_along");
        look(8, 12.3, G + 2.6, 2.4, 14.5, G + 0.5, 0.5);
        shot("chests_8_above");
        server(14, s -> {
            for (int x : new int[] {6, 10, 13, 15}) {
                BlockPos pos = new BlockPos(x, G, 0);
                s.overworld().blockEvent(pos, s.overworld().getBlockState(pos).getBlock(), 1, 1);
            }
        });
        look(8, 10.5, G + 1.9, 4.2, 10.5, G + 0.6, 0);
        shot("chests_9_open");
    }

    private static void statues() {
        int z = 200;
        look(40, 3.5, G + 1.3, z + 4.5, 3.5, G + 0.5, z);
        server(30, s -> {
            ServerLevel level = s.overworld();
            fill(level, -2, G, z - 2, 9, G + 2, z - 2, Blocks.STONE_BRICKS.defaultBlockState());
            command(s, "summon minecraft:copper_golem 0.5 " + G + " " + (z + 0.5) + " {NoAI:1b,Rotation:[0f,0f]}");
            level.setBlockAndUpdate(new BlockPos(2, G, z), Blocks.COPPER_GOLEM_STATUE.weathering().unaffected().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            dock(level, 4, G, z);
            star = dock(level, 6, G, z);
        });
        shot("golem_1_lineup");
        look(8, 4.5, G + 0.9, z + 2.1, 4.5, G + 0.5, z + 0.5);
        shot("golem_2_off_front");
        look(8, 6.2, G + 1.2, z - 1.2, 4.5, G + 0.5, z + 0.5);
        shot("golem_3_off_back");
        look(8, 6.4, G + 1.6, z + 1.6, 4.5, G + 0.1, z + 0.5);
        shot("dock_1_off");
        look(8, 6.5, G + 0.9, z + 2.3, 6.5, G + 0.5, z + 0.5);
        server(4, s -> s.overworld().setBlockAndUpdate(new BlockPos(6, G - 1, z), Blocks.REDSTONE_BLOCK.defaultBlockState()));
        for (int frame = 1; frame <= 5; frame++) {
            client(1, () -> {});
            shot("golem_4_wake_" + frame, 5);
        }
        follow(10, 2.0, 0.5, 0);
        shot("golem_5_on_front");
        follow(3, 2.0, 0.9, 150);
        shot("golem_6_on_back");
        follow(3, 2.2, 0.6, -70);
        shot("golem_7_on_side");
        look(8, 7.6, G + 1.4, z + 1.4, 6.5, G + 0.1, z + 0.5);
        shot("dock_2_on");
        server(10, s -> command(s, "time set midnight"));
        for (int frame = 1; frame <= 4; frame++) {
            follow(3, 1.6, 0.7, frame * 15 - 30);
            shot("golem_8_night_front_" + frame, 14);
        }
        follow(3, 2.2, 0.9, 160);
        shot("golem_9_night_back");
        look(8, 6.5, G + 1.8, z + 3.5, 5.5, G + 0.3, z + 0.5);
        shot("dock_3_night");
        server(10, s -> {
            command(s, "time set noon");
            s.overworld().setBlockAndUpdate(new BlockPos(6, G - 1, z), Blocks.DIRT.defaultBlockState());
        });
    }

    private static void work() {
        int z = 300;
        look(40, 7, G + 3.5, z + 8, 7, G, z + 1);
        server(30, s -> {
            ServerLevel level = s.overworld();
            fill(level, -1, G, z - 1, 14, G + 2, z - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            TinChestBlockEntity source = chest(level, 2, G, z, false, ChestType.SINGLE, null);
            source.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
            source.setItem(1, new ItemStack(Items.IRON_INGOT, 64));
            source.setItem(2, new ItemStack(Items.REDSTONE, 32));
            source.setItem(3, new ItemStack(Items.DIAMOND, 16));
            source.setItem(4, new ItemStack(Items.OAK_LOG, 64));
            chest(level, 4, G, z, false, ChestType.SINGLE, Items.COBBLESTONE);
            chest(level, 6, G, z, false, ChestType.SINGLE, Items.IRON_INGOT);
            chest(level, 8, G, z, false, ChestType.SINGLE, Items.REDSTONE);
            chest(level, 10, G, z, false, ChestType.SINGLE, Items.DIAMOND);
            chest(level, 12, G, z, true, ChestType.SINGLE, Items.OAK_LOG);
            star = dock(level, 7, G, z + 4);
            level.setBlockAndUpdate(new BlockPos(7, G - 1, z + 4), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        shot("work_00_wide");
        for (int frame = 1; frame <= 36; frame++) {
            int angle = switch (frame % 3) {
                case 0 -> 150;
                case 1 -> 25;
                default -> -70;
            };
            follow(3, 2.3, 0.8, angle);
            shot(String.format("work_%02d", frame), 9);
        }
        server(2, s -> star.setMode(TinGolem.Mode.PROUD));
        for (int frame = 1; frame <= 4; frame++) {
            follow(2, 2.2, 0.6, 20);
            shot("golem_proud_" + frame, 3);
        }
        server(2, s -> s.overworld().setBlockAndUpdate(new BlockPos(7, G - 1, z + 4), Blocks.DIRT.defaultBlockState()));
        for (int frame = 1; frame <= 12; frame++) {
            follow(3, 2.4, 0.9, frame % 2 == 0 ? 30 : 140);
            shot(String.format("home_%02d", frame), 12);
        }
        look(8, 7, G + 3.5, z + 8, 7, G, z + 1);
        shot("work_99_wide");
    }

    private static void retrieval() {
        int z = 400;
        look(40, 2.5, G + 1.6, z + 4.5, 2.5, G + 0.6, z);
        server(30, s -> {
            ServerLevel level = s.overworld();
            fill(level, -2, G, z - 1, 7, G + 2, z - 1, Blocks.STONE_BRICKS.defaultBlockState());
            BlockState block = Content.RETRIEVAL.get().defaultBlockState().setValue(RetrievalBlock.FACING, Direction.SOUTH);
            level.setBlockAndUpdate(new BlockPos(1, G, z), block);
            level.setBlockAndUpdate(new BlockPos(4, G, z), block);
            RetrievalBlockEntity lit = (RetrievalBlockEntity) level.getBlockEntity(new BlockPos(1, G, z));
            lit.setItem(RetrievalBlockEntity.FUEL, new ItemStack(Items.COAL, 12));
            lit.setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_2.get()));
            level.setBlockAndUpdate(new BlockPos(-1, G, z), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            level.setBlockAndUpdate(new BlockPos(6, G, z), Blocks.IRON_BLOCK.defaultBlockState());
            Item[] items = {Items.COBBLESTONE, Items.IRON_INGOT, Items.REDSTONE, Items.DIAMOND, Items.OAK_LOG, Items.COAL, Items.WHEAT, Items.BREAD,
                    Items.GOLD_INGOT, Items.LAPIS_LAZULI, Items.ENDER_PEARL, Items.STICK, Items.TORCH, Items.STONE, Items.DIRT, Items.SAND, Items.GLASS,
                    Items.OAK_PLANKS, Items.BONE, Items.STRING, Items.ARROW, Items.GUNPOWDER, Items.COPPER_INGOT, Items.EMERALD, Items.LEATHER, Items.PAPER,
                    Items.BOOK, Items.SUGAR_CANE, Items.CARROT, Items.POTATO, Items.APPLE, Items.FEATHER, Items.FLINT, Items.CLAY_BALL, Items.BRICK,
                    Items.QUARTZ, Items.GLOWSTONE_DUST, Items.SLIME_BALL, Items.EGG, Items.IRON_PICKAXE, Items.DIAMOND_SWORD, Items.BUCKET, Items.WATER_BUCKET,
                    Items.OBSIDIAN, Items.NETHERRACK, Items.SOUL_SAND, Items.BLAZE_ROD, Items.NETHER_WART, Items.ANDESITE, Items.GRANITE, Items.DIORITE,
                    Items.GRAVEL, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.RAW_IRON, Items.RAW_GOLD, Items.RAW_COPPER, Items.AMETHYST_SHARD,
                    Items.HONEYCOMB, Items.KELP, Items.COD, Items.SALMON, Items.BEEF, Items.PORKCHOP};
            int next = 0;
            for (int row = 0; row < 2; row++) {
                for (int i = 0; i < 4; i++) {
                    TinChestBlockEntity chest = chest(level, i * 2, G, z + 8 + row * 2, true, ChestType.SINGLE, null);
                    for (int slot = 0; slot < 36 && next < 400; slot++, next++) {
                        Item item = items[(next * 7) % items.length];
                        chest.setItem(slot, new ItemStack(item, Math.min(item.getDefaultMaxStackSize(), 1 + (next * 13) % 64)));
                    }
                }
            }
            TinChestBlockEntity bulk = chest(level, 8, G, z + 8, true, ChestType.SINGLE, Items.COBBLESTONE);
            for (int slot = 0; slot < 36; slot++) bulk.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        });
        shot("retrieval_1_blocks");
        look(8, 1.5, G + 0.9, z + 2.2, 1.5, G + 0.5, z);
        shot("retrieval_2_lit_close");
        look(8, 4.5, G + 0.9, z + 2.2, 4.5, G + 0.5, z);
        shot("retrieval_3_unlit_close");
        look(8, 3.4, G + 2.4, z + 2.4, 1.5, G + 0.4, z + 0.5);
        shot("retrieval_4_lit_above");
        server(10, s -> command(s, "time set midnight"));
        look(8, 2.5, G + 1.4, z + 3.6, 2.5, G + 0.5, z);
        shot("retrieval_5_night", 40);
        server(10, s -> command(s, "time set noon"));
    }

    private static void screens() {
        int z = 400;
        server(10, s -> {
            command(s, "gamemode survival @a");
            ServerPlayer player = player(s);
            player.teleportTo(s.overworld(), 2.5, G, z + 3.5, Set.of(), 180, 20, true);
            for (Item item : new Item[] {Content.TIN_GOLEM_ITEM.get(), Content.TIN_CHEST_ITEM.get(), Content.WIRELESS_TIN_CHEST_ITEM.get(), Content.RETRIEVAL_ITEM.get(),
                    Content.RANGE_CARD_1.get(), Content.RANGE_CARD_2.get(), Content.RANGE_CARD_3.get(), Items.COPPER_CHEST.weathering().unaffected(), Items.COPPER_GOLEM_STATUE.weathering().unaffected(), Items.COAL})
                player.getInventory().add(new ItemStack(item, item == Items.COAL ? 20 : 1));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Content.WIRELESS_TIN_CHEST_ITEM.get()));
        });
        client(4, () -> Minecraft.getInstance().gui.hud.toggle());
        shot("items_1_in_hand");
        client(6, () -> Minecraft.getInstance().gui.setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        shot("items_2_inventory");
        client(4, Showcase::close);
        use(new BlockPos(1, G, z));
        shot("gui_retrieval_1");
        click(220, 222, 6 + 8, 88 + 8);
        shot("gui_retrieval_2_by_amount");
        client(4, () -> {
            for (var child : Minecraft.getInstance().gui.screen().children()) if (child instanceof EditBox box) box.setValue("ore");
        });
        shot("gui_retrieval_3_search");
        client(4, Showcase::close);
        use(new BlockPos(4, G, z));
        shot("gui_retrieval_4_no_fuel");
        client(4, Showcase::close);
        server(10, s -> player(s).teleportTo(s.overworld(), 0.5, G, z + 6.5, Set.of(), 0, 30, true));
        use(new BlockPos(0, G, z + 8));
        shot("gui_chest_1_single");
        client(4, Showcase::close);
        server(10, s -> {
            player(s).teleportTo(s.overworld(), 10.5, G, 2.5, Set.of(), 180, 30, true);
            TinChestBlockEntity pair = (TinChestBlockEntity) s.overworld().getBlockEntity(new BlockPos(10, G, 0));
            for (int slot = 0; slot < 18; slot++) pair.setItem(slot * 2, new ItemStack(Items.REDSTONE, 1 + slot * 3));
        });
        client(30, () -> {});
        use(new BlockPos(10, G, 0));
        shot("gui_chest_2_pair");
        client(4, Showcase::close);
        // A vanilla chest, to compare what other mods add to its screen with what they add to ours.
        server(10, s -> {
            s.overworld().setBlockAndUpdate(new BlockPos(3, G, z + 8), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
            player(s).teleportTo(s.overworld(), 3.5, G, z + 6.5, Set.of(), 0, 30, true);
        });
        client(30, () -> {});
        use(new BlockPos(3, G, z + 8));
        shot("gui_chest_3_vanilla");
        client(4, Showcase::close);
        // Range card IV on claimed land, for the longest status line the retrieval screen has.
        server(10, s -> {
            ServerPlayer player = player(s);
            dominion.api.DominionApi.testClaim(Showcase.class, s.overworld(), new BlockPos(-20, G - 5, z - 20), new BlockPos(30, G + 20, z + 30), player.getUUID(), 2000);
            ((RetrievalBlockEntity) s.overworld().getBlockEntity(new BlockPos(1, G, z))).setItem(RetrievalBlockEntity.CARD, new ItemStack(Content.RANGE_CARD_4.get()));
            player.teleportTo(s.overworld(), 2.5, G, z + 3.5, Set.of(), 180, 20, true);
        });
        client(30, () -> {});
        use(new BlockPos(1, G, z));
        shot("gui_retrieval_5_domain");
        client(4, Showcase::close);
        server(4, s -> dominion.api.DominionApi.testRelease(Showcase.class));
    }

    // ----- steps -----

    private static void client(int ticksAfter, Runnable action) {
        STEPS.add(new Step(action, ticksAfter));
    }

    private static void server(int ticksAfter, Consumer<MinecraftServer> action) {
        client(ticksAfter, () -> {
            MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> action.accept(server));
        });
    }

    private static void shot(String name) {
        shot(name, 3);
    }

    private static void shot(String name, int ticksAfter) {
        client(2, () -> Minecraft.getInstance().gui.toastManager().clear());
        client(ticksAfter, () -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
        });
    }

    /** Puts the camera at one point, looking at another. */
    private static void look(int ticksAfter, double x, double y, double z, double atX, double atY, double atZ) {
        server(ticksAfter, s -> aim(s, x, y, z, atX, atY, atZ));
    }

    /** Puts the camera beside the golem being followed: {@code angle} 0 is straight in front of it, 180 behind. */
    private static void follow(int ticksAfter, double distance, double height, double angle) {
        server(ticksAfter, s -> {
            LOGGER.info("following the golem: {} at {}", star.mode(), star.position());
            double turn = (star.yBodyRot + angle) * Mth.DEG_TO_RAD;
            aim(s, star.getX() - Math.sin(turn) * distance, star.getY() + height, star.getZ() + Math.cos(turn) * distance, star.getX(), star.getY() + 0.5, star.getZ());
        });
    }

    private static void aim(MinecraftServer server, double x, double y, double z, double atX, double atY, double atZ) {
        double eye = player(server).getEyeHeight();
        Vec3 to = new Vec3(atX - x, atY - y, atZ - z);
        float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
        player(server).teleportTo(server.overworld(), x, y - eye, z, Set.of(), yaw, pitch, true);
    }

    /** Right-clicks a block as the player, to open its screen. */
    private static void use(BlockPos pos) {
        server(12, s -> {
            ServerLevel level = s.overworld();
            level.getBlockState(pos).useWithoutItem(level, player(s), new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
        });
    }

    /** Left-clicks a point of the open screen, given from the top left corner of its picture, which has the given size. */
    private static void click(int imageWidth, int imageHeight, int x, int y) {
        client(4, () -> {
            Screen screen = Minecraft.getInstance().gui.screen();
            if (screen != null) screen.mouseClicked(
                    new MouseButtonEvent((screen.width - imageWidth) / 2 + x, (screen.height - imageHeight) / 2 + y, new MouseButtonInfo(0, 0)), false);
        });
    }

    private static void close() {
        if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.closeContainer();
    }

    // ----- scene building -----

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) level.setBlockAndUpdate(pos, state);
    }

    /** A tin chest facing south. In a pair the left half is the one further east. */
    private static TinChestBlockEntity chest(ServerLevel level, int x, int y, int z, boolean wireless, ChestType type, Item label) {
        Block block = (wireless ? Content.WIRELESS_TIN_CHEST : Content.TIN_CHEST).get();
        BlockPos pos = new BlockPos(x, y, z);
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH).setValue(ChestBlock.TYPE, type));
        TinChestBlockEntity chest = (TinChestBlockEntity) level.getBlockEntity(pos);
        if (label != null) chest.setLabel(new ItemStack(label));
        return chest;
    }

    /** A home dock facing south, with its golem. */
    private static TinGolem dock(ServerLevel level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = Content.DOCK.get().defaultBlockState().setValue(DockBlock.FACING, Direction.SOUTH);
        level.setBlockAndUpdate(pos, state);
        state.getBlock().setPlacedBy(level, pos, state, null, new ItemStack(Content.TIN_GOLEM_ITEM.get()));
        return level.getEntitiesOfClass(TinGolem.class, new AABB(pos).inflate(0.5)).getFirst();
    }
}
