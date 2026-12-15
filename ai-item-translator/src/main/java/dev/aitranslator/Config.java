package dev.aitranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Configuração em config/ai-translator.json (criada automaticamente na primeira execução). */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** "anthropic" ou "openai" (qualquer API compatível: OpenAI, OpenRouter, Groq, Ollama, LM Studio...). */
    public String provider = "anthropic";
    /** Chave da API. Também pode vir da variável de ambiente AI_TRANSLATOR_API_KEY. */
    public String apiKey = "";
    /** Vazio = padrão do provedor. */
    public String baseUrl = "";
    /** Vazio = padrão do provedor (anthropic: claude-haiku-5-5). Para "openai" é obrigatório informar. */
    public String model = "";
    /** "auto" = usa o idioma selecionado no jogo. Ou um código como "pt_br". */
    public String targetLanguage = "auto";
    /** Quantidade de textos por requisição. */
    public int batchSize = 40;
    /** Limite de textos novos traduzidos por execução (controle de custo). */
    public int maxKeysPerRun = 3000;
    /** Só traduz chaves que começam com um destes prefixos. Use ["*"] para traduzir tudo. */
    public List<String> keyPrefixes = new ArrayList<>(List.of(
            "item.", "block.", "entity.", "itemGroup.", "effect.", "enchantment.", "fluid_type."));
    /** IDs de mods que nunca devem ser traduzidos. */
    public List<String> ignoredMods = new ArrayList<>();

    public static Config load(Path file) {
        Config cfg = new Config();
        try {
            if (Files.exists(file)) {
                Config read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Config.class);
                if (read != null) cfg = read;
            }
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(cfg), StandardCharsets.UTF_8); // regrava com campos novos
        } catch (IOException | RuntimeException e) {
            AiTranslatorMod.LOGGER.error("Falha ao carregar a configuração, usando padrão", e);
        }
        String env = System.getenv("AI_TRANSLATOR_API_KEY");
        if (env != null && !env.isBlank()) cfg.apiKey = env.trim();
        if (cfg.batchSize < 1) cfg.batchSize = 40;
        return cfg;
    }
}
