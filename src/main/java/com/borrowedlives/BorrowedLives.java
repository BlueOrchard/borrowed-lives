package com.borrowedlives;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.borrowedlives.network.LivesPayload;
import com.borrowedlives.registry.ModRegistries;
import com.borrowedlives.test.BorrowedLivesTests;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(BorrowedLives.MODID)
public class BorrowedLives {
    public static final String MODID = "borrowedlives";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BorrowedLives(IEventBus modEventBus, ModContainer modContainer) {
        ModRegistries.register(modEventBus);
        BorrowedLivesTests.register(modEventBus);
        modEventBus.addListener(LivesPayload::register);

        // Synced config: stored per world (in its syncedconfig folder) and sent to clients.
        modContainer.registerConfig(ModConfig.Type.SYNCED, Config.SPEC);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
