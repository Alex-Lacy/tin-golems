package io.github.alexlacy.tingolems.client;

import io.github.alexlacy.tingolems.Content;
import io.github.alexlacy.tingolems.TinGolems;
import io.github.alexlacy.tingolems.retrieval.RetrievalMenu;
import io.github.alexlacy.tingolems.retrieval.RetrievalPayloads;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Everything the mod registers on the client: screens, renderers, models and the retrieval list's receiver. */
@EventBusSubscriber(modid = TinGolems.MOD_ID, value = Dist.CLIENT)
public final class TinGolemsClient {
    private TinGolemsClient() {}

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
