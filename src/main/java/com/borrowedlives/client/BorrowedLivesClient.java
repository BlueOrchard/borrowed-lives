package com.borrowedlives.client;

import com.borrowedlives.BorrowedLives;
import com.borrowedlives.registry.ModRegistries;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = BorrowedLives.MODID, dist = Dist.CLIENT)
public class BorrowedLivesClient {
    public BorrowedLivesClient(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(LivesHud::register);
        modEventBus.addListener(BorrowedLivesClient::registerRenderers);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistries.ALTAR_BLOCK_ENTITY.get(), AltarRenderer::new);
    }
}
