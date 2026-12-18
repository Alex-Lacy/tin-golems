package io.github.alexlacy.tingolems;

import com.mojang.logging.LogUtils;
import io.github.alexlacy.tingolems.chest.ChestIndex;
import io.github.alexlacy.tingolems.chest.TinChestBlock;
import io.github.alexlacy.tingolems.gametest.TinGolemsGameTests;
import io.github.alexlacy.tingolems.golem.TinGolem;
import io.github.alexlacy.tingolems.retrieval.RetrievalPayloads;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * Tin Golems, a storage mod. Items go into an unlabeled tin chest, tin golems carry them to the chests labeled for
 * them, and a retrieval block hands back whatever the wireless tin chests around it hold.
 */
@Mod(TinGolems.MOD_ID)
public final class TinGolems {
    public static final String MOD_ID = "tingolems";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TinGolems(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SYNCED, Config.SPEC);
        Content.register(modBus);
        TinGolemsGameTests.register(modBus);
        modBus.addListener(RetrievalPayloads::register);
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(Content.TIN_GOLEM.get(), TinGolem.createAttributes().build()));
        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener(TinChestBlock::onRightClickBlock);
        gameBus.addListener((ServerStoppedEvent event) -> ChestIndex.clearAll());
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
