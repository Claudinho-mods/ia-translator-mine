package br.com.aiitemtranslator;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AIItemTranslatorClient implements ClientModInitializer {
    public static final String MOD_ID = "ai_item_translator";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        TranslationManager.initialize();
        registerCommands();
        LOGGER.info("AI Item Translator iniciado. Idioma de destino: {}", TranslationManager.getTargetLanguage());
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommands.literal("ait")
                .then(ClientCommands.literal("scan").executes(context -> {
                    int checked = TranslationManager.scanMissingItemAndBlockKeys();
                    context.getSource().sendFeedback(Component.literal(
                        "[AI Translator] " + checked + " chaves verificadas. " +
                        "Somente as que não possuem tradução no idioma atual entram na fila."
                    ));
                    return 1;
                }))
                .then(ClientCommands.literal("status").executes(context -> {
                    context.getSource().sendFeedback(Component.literal(TranslationManager.getStatusLine()));
                    return 1;
                }))
                .then(ClientCommands.literal("reload").executes(context -> {
                    TranslationManager.reloadConfiguration();
                    context.getSource().sendFeedback(Component.literal(
                        "[AI Translator] Configuração recarregada. Reinicie o jogo para alterar o locale de destino."
                    ));
                    return 1;
                }))
            )
        );
    }
}
