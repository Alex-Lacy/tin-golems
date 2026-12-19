package tingolems;

import tingolems.chest.TinChestBlock;
import tingolems.chest.TinChestBlockEntity;
import tingolems.chest.TinChestMenu;
import tingolems.golem.DockBlock;
import tingolems.golem.DockBlockEntity;
import tingolems.golem.TinGolem;
import tingolems.retrieval.RangeCardItem;
import tingolems.retrieval.RetrievalBlock;
import tingolems.retrieval.RetrievalBlockEntity;
import tingolems.retrieval.RetrievalMenu;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the mod registers. */
public final class Content {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TinGolems.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TinGolems.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TinGolems.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, TinGolems.MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, TinGolems.MOD_ID);
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(TinGolems.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TinGolems.MOD_ID);

    // ----- sounds -----

    public static final DeferredHolder<SoundEvent, SoundEvent> CHEST_OPEN = sound("block.tin_chest.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHEST_CLOSE = sound("block.tin_chest.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> LABEL_SET = sound("block.tin_chest.label_set");
    public static final DeferredHolder<SoundEvent, SoundEvent> LABEL_REMOVE = sound("block.tin_chest.label_remove");
    public static final DeferredHolder<SoundEvent, SoundEvent> RETRIEVAL_HUM = sound("block.retrieval.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> RETRIEVAL_ON = sound("block.retrieval.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> RETRIEVAL_OFF = sound("block.retrieval.off");
    public static final DeferredHolder<SoundEvent, SoundEvent> RETRIEVAL_TAKE = sound("block.retrieval.take");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOCK_ON = sound("block.home_dock.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOCK_OFF = sound("block.home_dock.off");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_PLACE = sound("entity.tin_golem.place");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_WAKE = sound("entity.tin_golem.wake");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_SLEEP = sound("entity.tin_golem.sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_PROUD = sound("entity.tin_golem.proud");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_HIT = sound("entity.tin_golem.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_BREAK = sound("entity.tin_golem.break");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_HURT = sound("entity.tin_golem.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_STEP = sound("entity.tin_golem.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_SPIN = sound("entity.tin_golem.spin");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_ITEM_GET = sound("entity.tin_golem.item_get");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_ITEM_NO_GET = sound("entity.tin_golem.item_no_get");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_ITEM_DROP = sound("entity.tin_golem.item_drop");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLEM_ITEM_NO_DROP = sound("entity.tin_golem.item_no_drop");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(TinGolems.id(name)));
    }

    // ----- tin chests -----

    public static final DeferredBlock<TinChestBlock> TIN_CHEST = BLOCKS.registerBlock("tin_chest", p -> new TinChestBlock(false, p),
            p -> p.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.COPPER).instrument(NoteBlockInstrument.IRON_XYLOPHONE)
                    .requiresCorrectToolForDrops());
    public static final DeferredBlock<TinChestBlock> WIRELESS_TIN_CHEST = BLOCKS.registerBlock("wireless_tin_chest", p -> new TinChestBlock(true, p),
            p -> p.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.COPPER).instrument(NoteBlockInstrument.IRON_XYLOPHONE)
                    .requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> TIN_CHEST_ITEM = ITEMS.registerSimpleBlockItem(TIN_CHEST);
    public static final DeferredItem<BlockItem> WIRELESS_TIN_CHEST_ITEM = ITEMS.registerSimpleBlockItem(WIRELESS_TIN_CHEST);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TinChestBlockEntity>> TIN_CHEST_BE = BLOCK_ENTITIES.register("tin_chest",
            () -> new BlockEntityType<>(TinChestBlockEntity::new, TIN_CHEST.get(), WIRELESS_TIN_CHEST.get()));
    // Typed as vanilla's chest menu: a tin chest's menu and screen are vanilla's, with a wider layout.
    public static final DeferredHolder<MenuType<?>, MenuType<ChestMenu>> TIN_CHEST_MENU = MENUS.register("tin_chest",
            () -> new MenuType<>((id, inventory) -> new TinChestMenu(Content.TIN_CHEST_MENU.get(), id, inventory, TinChestMenu.SINGLE_ROWS), FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<ChestMenu>> TIN_CHEST_DOUBLE_MENU = MENUS.register("tin_chest_double",
            () -> new MenuType<>((id, inventory) -> new TinChestMenu(Content.TIN_CHEST_DOUBLE_MENU.get(), id, inventory, TinChestMenu.DOUBLE_ROWS), FeatureFlags.VANILLA_SET));

    // ----- retrieval -----

    public static final DeferredBlock<RetrievalBlock> RETRIEVAL = BLOCKS.registerBlock("retrieval_block", RetrievalBlock::new,
            p -> p.mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.COPPER).instrument(NoteBlockInstrument.IRON_XYLOPHONE)
                    .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(RetrievalBlock.LIT) ? 7 : 0));
    public static final DeferredItem<BlockItem> RETRIEVAL_ITEM = ITEMS.registerSimpleBlockItem(RETRIEVAL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RetrievalBlockEntity>> RETRIEVAL_BE = BLOCK_ENTITIES.register("retrieval_block",
            () -> new BlockEntityType<>(RetrievalBlockEntity::new, RETRIEVAL.get()));
    public static final DeferredHolder<MenuType<?>, MenuType<RetrievalMenu>> RETRIEVAL_MENU = MENUS.register("retrieval",
            () -> new MenuType<>(RetrievalMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredItem<RangeCardItem> RANGE_CARD_1 = ITEMS.registerItem("range_card_tier_1", p -> new RangeCardItem(1, p),
            p -> p.stacksTo(16));
    public static final DeferredItem<RangeCardItem> RANGE_CARD_2 = ITEMS.registerItem("range_card_tier_2", p -> new RangeCardItem(2, p),
            p -> p.stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<RangeCardItem> RANGE_CARD_3 = ITEMS.registerItem("range_card_tier_3", p -> new RangeCardItem(3, p),
            p -> p.stacksTo(16).rarity(Rarity.RARE));
    /** Reaches the owner's whole domain; only made with Dominion installed (its recipe needs it). */
    public static final DeferredItem<RangeCardItem> RANGE_CARD_4 = ITEMS.registerItem("range_card_tier_4", p -> new RangeCardItem(RangeCardItem.DOMAIN_TIER, p),
            p -> p.stacksTo(16).rarity(Rarity.EPIC));

    // ----- tin golem -----

    public static final DeferredBlock<DockBlock> DOCK = BLOCKS.registerBlock("home_dock", DockBlock::new,
            p -> p.mapColor(MapColor.METAL).strength(1.5F, 6.0F).sound(SoundType.COPPER).noLootTable().noOcclusion()
                    .lightLevel(state -> state.getValue(DockBlock.POWERED) ? 5 : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DockBlockEntity>> DOCK_BE = BLOCK_ENTITIES.register("home_dock",
            () -> new BlockEntityType<>(DockBlockEntity::new, DOCK.get()));
    public static final DeferredHolder<EntityType<?>, EntityType<TinGolem>> TIN_GOLEM = ENTITIES.registerEntityType("tin_golem", TinGolem::new,
            MobCategory.MISC, b -> b.sized(0.49F, 0.98F).eyeHeight(0.8125F).clientTrackingRange(10));
    /** The golem in item form. Placing it puts down the home dock with the golem standing on it. */
    public static final DeferredItem<BlockItem> TIN_GOLEM_ITEM = ITEMS.registerItem("tin_golem", p -> new BlockItem(Content.DOCK.get(), p),
            p -> p.useItemDescriptionPrefix().stacksTo(16));

    // ----- creative tab -----

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("tingolems", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tingolems"))
            .icon(() -> new ItemStack(TIN_CHEST_ITEM.get()))
            .displayItems((params, out) -> {
                out.accept(TIN_CHEST_ITEM.get());
                out.accept(WIRELESS_TIN_CHEST_ITEM.get());
                out.accept(TIN_GOLEM_ITEM.get());
                out.accept(RETRIEVAL_ITEM.get());
                out.accept(RANGE_CARD_1.get());
                out.accept(RANGE_CARD_2.get());
                out.accept(RANGE_CARD_3.get());
                if (tingolems.domain.Domain.present()) out.accept(RANGE_CARD_4.get());
            })
            .build());

    private Content() {}

    /** A tin chest as other mods see it: one inventory for a single chest, both halves together for a pair. */
    private static final DoubleBlockCombiner.Combiner<ChestBlockEntity, ResourceHandler<ItemResource>> CHEST_ITEMS = new DoubleBlockCombiner.Combiner<>() {
        @Override
        public ResourceHandler<ItemResource> acceptDouble(ChestBlockEntity first, ChestBlockEntity second) {
            return new CombinedResourceHandler<>(VanillaContainerWrapper.of(first), VanillaContainerWrapper.of(second));
        }

        @Override
        public ResourceHandler<ItemResource> acceptSingle(ChestBlockEntity chest) {
            return VanillaContainerWrapper.of(chest);
        }

        @Override
        public ResourceHandler<ItemResource> acceptNone() {
            return null;
        }
    };

    /**
     * NeoForge only tells other mods about the inventories of vanilla blocks, so pipes, sorters and inventory tools
     * would not see ours without this. Tin chests answer like vanilla chests do. The retrieval block answers with its
     * fuel slot only, under the same rules a hopper gets.
     */
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.Item.BLOCK,
                (level, pos, state, _, _) -> ((TinChestBlock) state.getBlock()).combine(state, level, pos, true).apply(CHEST_ITEMS),
                TIN_CHEST.get(), WIRELESS_TIN_CHEST.get());
        // Asked without a side, a sided inventory would hand out every slot, the range card included. All sides of the
        // retrieval block follow the same rules, so answer as one of them.
        event.registerBlockEntity(Capabilities.Item.BLOCK, RETRIEVAL_BE.get(),
                (retrieval, side) -> new WorldlyContainerWrapper(retrieval, side == null ? Direction.DOWN : side));
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(Content::capabilities);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        SOUNDS.register(modBus);
        ENTITIES.register(modBus);
        TABS.register(modBus);
    }
}
