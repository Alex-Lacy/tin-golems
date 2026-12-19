package tingolems.client;

import tingolems.Content;
import tingolems.TinGolems;
import tingolems.retrieval.RetrievalMenu;
import tingolems.retrieval.RetrievalPayloads;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Everything the mod registers on the client: screens, renderers, models and the retrieval list's receiver. */
@EventBusSubscriber(modid = TinGolems.MOD_ID, value = Dist.CLIENT)
public final class TinGolemsClient {
    private TinGolemsClient() {}

    /** How to label a chest is not something a player can guess, so its item says so. */
    @SubscribeEvent
    static void tooltips(ItemTooltipEvent event) {
        boolean wireless = event.getItemStack().is(Content.WIRELESS_TIN_CHEST_ITEM.get());
        if (!wireless && !event.getItemStack().is(Content.TIN_CHEST_ITEM.get())) return;
        if (wireless) event.getToolTip().add(Component.translatable("tooltip.tingolems.wireless_tin_chest").withStyle(ChatFormatting.GRAY));
        event.getToolTip().add(Component.translatable("tooltip.tingolems.tin_chest.label").withStyle(ChatFormatting.GRAY));
        event.getToolTip().add(Component.translatable("tooltip.tingolems.tin_chest.unlabel").withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(Content.TIN_CHEST_MENU.get(), TinChestScreen::new);
        event.register(Content.TIN_CHEST_DOUBLE_MENU.get(), TinChestScreen::new);
        event.register(Content.RETRIEVAL_MENU.get(), RetrievalScreen::new);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TinChestRenderer.FRAME_LAYERS.single(), () -> TinChestRenderer.frameLayer(ChestType.SINGLE));
        event.registerLayerDefinition(TinChestRenderer.FRAME_LAYERS.left(), () -> TinChestRenderer.frameLayer(ChestType.LEFT));
        event.registerLayerDefinition(TinChestRenderer.FRAME_LAYERS.right(), () -> TinChestRenderer.frameLayer(ChestType.RIGHT));
        event.registerLayerDefinition(TinGolemRenderer.LAYER, TinGolemModel::createBodyLayer);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Content.TIN_CHEST_BE.get(), TinChestRenderer::new);
        event.registerEntityRenderer(Content.TIN_GOLEM.get(), TinGolemRenderer::new);
    }

    @SubscribeEvent
    static void payloads(RegisterClientPayloadHandlersEvent event) {
        event.register(RetrievalPayloads.Contents.TYPE, (contents, context) -> {
            if (context.player().containerMenu instanceof RetrievalMenu menu && menu.containerId == contents.containerId()) menu.receive(contents);
        });
    }
}
