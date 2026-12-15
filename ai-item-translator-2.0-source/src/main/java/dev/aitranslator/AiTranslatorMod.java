package dev.aitranslator;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AiTranslatorMod implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("AiTranslator");

    @Override
    public void onInitializeClient() {
        Config cfg = Config.load(FabricLoader.getInstance().getConfigDir().resolve("ai-translator.json"));
        TranslationManager manager = new TranslationManager(cfg);
        ClientTickEvents.END_CLIENT_TICK.register(manager::tick);
        LOGGER.info("AI Item Translator iniciado (provedor: {})", cfg.provider);
    }
}
