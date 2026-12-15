package dev.aitranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Configuração em config/ai-translator.json. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * Provedores: "openai", "anthropic" ou "ollama".
     * OpenAI também aceita APIs compatíveis (OpenRouter, Groq, LM Studio etc.) via baseUrl.
     */
    public String provider = "openai";
    public String apiKey = "";
    /** URL base: OpenAI https://api.openai.com/v1; Anthropic https://api.anthropic.com;
     * Ollama http://localhost:11434. Vazio usa o padrão do provedor. */
    public String baseUrl = "";
    /** Modelo do provedor. Vazio usa o padrão sugerido para aquele provedor. */
    public String model = "";
    /** "auto" usa o idioma do Minecraft; também aceita "pt_br". */
    public String targetLanguage = "auto";
    public int batchSize = 25;
    public int maxKeysPerRun = 3000;
    public List<String> keyPrefixes = new ArrayList<>(List.of(
            "item.", "block.", "entity.", "itemGroup.", "effect.",
            "enchantment.", "fluid_type.", "trim_material.", "trim_pattern."));
    public List<String> ignoredMods = new ArrayList<>();

    public static Config load(Path file) {
        Config cfg = new Config();
        try {
            if (Files.exists(file)) {
                Config read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Config.class);
                if (read != null) cfg = read;
            }
            if (cfg.provider == null || cfg.provider.isBlank()) cfg.provider = "openai";
            cfg.provider = cfg.provider.trim().toLowerCase(java.util.Locale.ROOT);
            if (!List.of("openai", "anthropic", "ollama").contains(cfg.provider)) {
                AiTranslatorMod.LOGGER.warn("Provedor '{}' inválido; usando openai.", cfg.provider);
                cfg.provider = "openai";
            }
            if (cfg.apiKey == null) cfg.apiKey = "";
            if (cfg.baseUrl == null) cfg.baseUrl = "";
            if (cfg.model == null) cfg.model = "";
            if (cfg.targetLanguage == null || cfg.targetLanguage.isBlank()) cfg.targetLanguage = "auto";
            if (cfg.keyPrefixes == null || cfg.keyPrefixes.isEmpty()) cfg.keyPrefixes = new ArrayList<>(List.of("*"));
            if (cfg.ignoredMods == null) cfg.ignoredMods = new ArrayList<>();
            cfg.batchSize = Math.max(1, Math.min(cfg.batchSize, 100));
            cfg.maxKeysPerRun = Math.max(1, Math.min(cfg.maxKeysPerRun, 20000));
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(cfg), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            AiTranslatorMod.LOGGER.error("Falha ao carregar a configuração; usando padrão.", e);
        }
        String env = System.getenv("AI_TRANSLATOR_API_KEY");
        if (env != null && !env.isBlank()) cfg.apiKey = env.trim();
        return cfg;
    }
}
