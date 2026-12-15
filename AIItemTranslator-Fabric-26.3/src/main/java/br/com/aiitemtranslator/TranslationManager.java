package br.com.aiitemtranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.locale.Language;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Client-side translation service. Translation requests run off the render thread.
 */
public final class TranslationManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path MOD_CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("ai-item-translator");
    private static final Path CONFIG_FILE = MOD_CONFIG_DIR.resolve("config.json");
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build();
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AI-Item-Translator");
        thread.setDaemon(true);
        return thread;
    });

    private static final Map<String, String> ENGLISH_TEXTS = new ConcurrentHashMap<>();
    private static final Map<String, String> TRANSLATIONS = new ConcurrentHashMap<>();
    private static final Set<String> OFFICIAL_TARGET_KEYS = ConcurrentHashMap.newKeySet();
    private static final Set<String> QUEUED = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> FAILED_AT = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<String> QUEUE = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static volatile Config config = Config.defaults();
    private static volatile boolean warnedMissingApiKey = false;

    private TranslationManager() {
    }

    public static void initialize() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }

        try {
            Files.createDirectories(MOD_CONFIG_DIR);
            loadOrCreateConfig();
            loadCache();
            scanLanguageFiles();
            WORKER.scheduleWithFixedDelay(TranslationManager::processNextBatch, 700, 900, TimeUnit.MILLISECONDS);
            AIItemTranslatorClient.LOGGER.info(
                "AI Item Translator: {} textos-fonte encontrados em {} mods. Cache: {} traduções.",
                ENGLISH_TEXTS.size(), FabricLoader.getInstance().getAllMods().size(), TRANSLATIONS.size()
            );
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.error("Não foi possível iniciar o AI Item Translator", exception);
        }
    }

    /**
     * Called by the Language mixin only when Minecraft could not resolve the key.
     * Returns the English source text immediately while the AI translation is pending.
     */
    public static String onMissingTranslationKey(String key, String currentlyResolvedText) {
        if (!isSupportedModKey(key) || !config.enabled || !isTargetLocaleActive()) {
            return null;
        }
        // An explicit entry in pt_br.json (or the configured locale) is authoritative,
        // even when the author intentionally kept the English spelling.
        if (OFFICIAL_TARGET_KEYS.contains(key)) {
            return null;
        }

        String translated = TRANSLATIONS.get(key);
        if (translated != null && !translated.isBlank()) {
            return translated;
        }

        String source = ENGLISH_TEXTS.get(key);
        if (source == null || source.isBlank()) {
            return null;
        }
        // Some Minecraft language stacks fall back to en_us instead of returning
        // the raw key. If a resource pack supplied a different localized value,
        // leave that value alone.
        if (currentlyResolvedText != null && !currentlyResolvedText.equals(key)
                && !currentlyResolvedText.equals(source)) {
            return null;
        }

        queueTranslation(key);
        return source;
    }

    /**
     * Walks the loaded mods' English language files and asks Minecraft's active Language
     * instance to resolve each item/block key. The mixin queues only keys actually missing
     * from the selected language, so existing translations are left untouched.
     */
    public static int scanMissingItemAndBlockKeys() {
        int inspected = 0;
        if (!isTargetLocaleActive()) {
            AIItemTranslatorClient.LOGGER.warn(
                "O idioma do Minecraft precisa ser {} para executar a varredura configurada.", config.targetLocale
            );
            return 0;
        }
        try {
            Language language = Language.getInstance();
            for (String key : ENGLISH_TEXTS.keySet()) {
                if (isSupportedModKey(key)) {
                    language.getOrDefault(key);
                    inspected++;
                }
            }
        } catch (Throwable throwable) {
            AIItemTranslatorClient.LOGGER.warn("Falha ao verificar chaves de tradução", throwable);
        }
        return inspected;
    }

    public static void reloadConfiguration() {
        try {
            loadOrCreateConfig();
            AIItemTranslatorClient.LOGGER.info("Configuração recarregada.");
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.error("Falha ao recarregar config.json", exception);
        }
    }

    public static String getTargetLanguage() {
        return config.targetLanguage;
    }

    public static String getStatusLine() {
        boolean hasKey = !getApiKey().isBlank();
        return "[AI Translator] Cache: " + TRANSLATIONS.size() +
            " traduções | Textos-fonte: " + ENGLISH_TEXTS.size() +
            " | Na fila: " + QUEUED.size() +
            " | Idioma: " + config.targetLocale +
            " | API: " + (hasKey ? "configurada" : "sem chave API");
    }

    private static boolean isTargetLocaleActive() {
        try {
            String selected = Minecraft.getInstance().getLanguageManager().getSelected();
            return selected != null && selected.equalsIgnoreCase(config.targetLocale);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSupportedModKey(String key) {
        if (key == null) {
            return false;
        }

        String[] parts = key.split("\\.", 3);
        if (parts.length < 3 || parts[1].equals("minecraft")) {
            return false;
        }

        return switch (parts[0]) {
            case "item", "block", "itemGroup", "tooltip" -> true;
            default -> false;
        };
    }

    private static void queueTranslation(String key) {
        if (getApiKey().isBlank()) {
            if (!warnedMissingApiKey) {
                warnedMissingApiKey = true;
                AIItemTranslatorClient.LOGGER.warn(
                    "Nenhuma chave de API configurada. Os nomes permanecem em inglês. " +
                    "Configure apiKey em config/ai-item-translator/config.json."
                );
            }
            return;
        }

        if (TRANSLATIONS.containsKey(key) || !QUEUED.add(key)) {
            return;
        }

        Long failedAt = FAILED_AT.get(key);
        if (failedAt != null && System.currentTimeMillis() - failedAt < 60_000L) {
            QUEUED.remove(key);
            return;
        }
        QUEUE.add(key);
    }

    private static void processNextBatch() {
        if (!config.enabled || getApiKey().isBlank()) {
            return;
        }

        int batchLimit = Math.max(1, Math.min(config.batchSize, 32));
        Map<String, String> batch = new LinkedHashMap<>();
        while (batch.size() < batchLimit) {
            String key = QUEUE.poll();
            if (key == null) {
                break;
            }
            String source = ENGLISH_TEXTS.get(key);
            if (source != null && !source.isBlank() && !TRANSLATIONS.containsKey(key)) {
                batch.put(key, source);
            } else {
                QUEUED.remove(key);
            }
        }

        if (batch.isEmpty()) {
            return;
        }

        try {
            Map<String, String> result = requestTranslations(batch);
            int saved = 0;
            for (String key : batch.keySet()) {
                String translated = result.get(key);
                if (translated != null && !translated.isBlank()) {
                    TRANSLATIONS.put(key, translated.trim());
                    FAILED_AT.remove(key);
                    saved++;
                } else {
                    FAILED_AT.put(key, System.currentTimeMillis());
                }
                QUEUED.remove(key);
            }
            saveCache();
            if (saved > 0) {
                AIItemTranslatorClient.LOGGER.info("IA traduziu {} texto(s) para {}.", saved, config.targetLanguage);
            }
        } catch (Exception exception) {
            long now = System.currentTimeMillis();
            for (String key : batch.keySet()) {
                FAILED_AT.put(key, now);
                QUEUED.remove(key);
            }
            AIItemTranslatorClient.LOGGER.warn("Falha na tradução por IA: {}", exception.getMessage());
        }
    }

    private static Map<String, String> requestTranslations(Map<String, String> batch) throws IOException, InterruptedException {
        JsonObject sourceObject = new JsonObject();
        batch.forEach(sourceObject::addProperty);

        String systemPrompt = "Você é tradutor profissional de localização de jogos. " +
            "Traduza textos de Minecraft e mods para " + config.targetLanguage + ". " +
            "Use nomes curtos e naturais, respeitando o contexto de itens, blocos e ferramentas. " +
            "Preserve exatamente placeholders como %s, %1$s, {0}, ${name}, códigos de formatação §, " +
            "sequências \\n e tags. Não traduza identificadores técnicos, marcas ou nomes próprios sem necessidade. " +
            "Responda SOMENTE com um objeto JSON, mantendo as mesmas chaves e uma tradução em cada valor.";

        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("model", config.model);
        var messages = new com.google.gson.JsonArray();
        JsonObject systemMessage = new JsonObject();
        systemMessage.addProperty("role", "system");
        systemMessage.addProperty("content", systemPrompt);
        messages.add(systemMessage);
        JsonObject userMessage = new JsonObject();
        userMessage.addProperty("role", "user");
        userMessage.addProperty("content", "Traduza este conjunto de chaves e textos de origem:\n" + sourceObject);
        messages.add(userMessage);
        requestBody.add("messages", messages);

        HttpRequest request = HttpRequest.newBuilder(URI.create(getChatCompletionsUrl()))
            .timeout(Duration.ofSeconds(60))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + getApiKey())
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(requestBody), StandardCharsets.UTF_8))
            .build();

        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP " + response.statusCode() + ": " + abbreviate(response.body(), 300));
        }

        JsonObject responseJson = JsonParser.parseString(response.body()).getAsJsonObject();
        String content = responseJson.getAsJsonArray("choices")
            .get(0).getAsJsonObject()
            .getAsJsonObject("message")
            .get("content").getAsString();
        content = stripMarkdownFence(content);
        JsonObject translations = JsonParser.parseString(content).getAsJsonObject();

        Map<String, String> result = new LinkedHashMap<>();
        for (String key : batch.keySet()) {
            JsonElement value = translations.get(key);
            if (value != null && value.isJsonPrimitive()) {
                result.put(key, value.getAsString());
            }
        }
        return result;
    }

    private static String getChatCompletionsUrl() {
        String base = config.apiBaseUrl == null ? "https://api.openai.com/v1" : config.apiBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/chat/completions")) {
            return base;
        }
        return base + "/chat/completions";
    }

    private static String getApiKey() {
        String environmentKey = System.getenv("OPENAI_API_KEY");
        if (environmentKey != null && !environmentKey.isBlank()) {
            return environmentKey.trim();
        }
        return config.apiKey == null ? "" : config.apiKey.trim();
    }

    private static String stripMarkdownFence(String content) {
        String value = content == null ? "" : content.trim();
        if (value.startsWith("```")) {
            int firstLine = value.indexOf('\n');
            int lastFence = value.lastIndexOf("```");
            if (firstLine >= 0 && lastFence > firstLine) {
                value = value.substring(firstLine + 1, lastFence).trim();
            }
        }
        return value;
    }

    private static String abbreviate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String clean = value.replace('\n', ' ').replace('\r', ' ');
        return clean.length() <= maxLength ? clean : clean.substring(0, maxLength) + "…";
    }

    private static void scanLanguageFiles() {
        int loadedFiles = 0;
        OFFICIAL_TARGET_KEYS.clear();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            for (Path root : mod.getRootPaths()) {
                Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) {
                    continue;
                }

                try (Stream<Path> namespaces = Files.list(assets)) {
                    for (Path namespace : namespaces.filter(Files::isDirectory).toList()) {
                        Path langDir = namespace.resolve("lang");
                        if (!Files.isDirectory(langDir)) {
                            continue;
                        }
                        Path enGb = langDir.resolve("en_gb.json");
                        Path enUs = langDir.resolve("en_us.json");
                        if (Files.isRegularFile(enGb)) {
                            loadLanguageFile(enGb, false);
                            loadedFiles++;
                        }
                        if (Files.isRegularFile(enUs)) {
                            loadLanguageFile(enUs, true);
                            loadedFiles++;
                        }
                        Path targetLanguageFile = langDir.resolve(config.targetLocale.toLowerCase() + ".json");
                        if (Files.isRegularFile(targetLanguageFile)) {
                            loadTargetLanguageFile(targetLanguageFile);
                            loadedFiles++;
                        }
                    }
                } catch (IOException exception) {
                    AIItemTranslatorClient.LOGGER.debug("Não foi possível ler os idiomas do mod {}", mod.getMetadata().getId(), exception);
                }
            }
        }
        AIItemTranslatorClient.LOGGER.debug("{} arquivos de idioma inglês lidos.", loadedFiles);
    }

    private static void loadTargetLanguageFile(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (String key : json.keySet()) {
                if (isSupportedModKey(key)) {
                    OFFICIAL_TARGET_KEYS.add(key);
                }
            }
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.debug("Arquivo de idioma-alvo ignorado: {}", file, exception);
        }
    }

    private static void loadLanguageFile(Path file, boolean prefer) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                if (!isSupportedModKey(entry.getKey()) || !entry.getValue().isJsonPrimitive()) {
                    continue;
                }
                String value = entry.getValue().getAsString();
                if (prefer) {
                    ENGLISH_TEXTS.put(entry.getKey(), value);
                } else {
                    ENGLISH_TEXTS.putIfAbsent(entry.getKey(), value);
                }
            }
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.debug("Arquivo de idioma ignorado: {}", file, exception);
        }
    }

    private static void loadOrCreateConfig() throws IOException {
        if (!Files.exists(CONFIG_FILE)) {
            config = Config.defaults();
            saveConfig();
            return;
        }

        try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
            Config loaded = GSON.fromJson(reader, Config.class);
            config = loaded == null ? Config.defaults() : loaded.withDefaults();
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.warn("config.json inválido; será usado o padrão.", exception);
            config = Config.defaults();
            saveConfig();
        }
    }

    private static void saveConfig() throws IOException {
        Files.createDirectories(MOD_CONFIG_DIR);
        try (Writer writer = Files.newBufferedWriter(CONFIG_FILE, StandardCharsets.UTF_8)) {
            GSON.toJson(config, writer);
        }
    }

    private static Path getCacheFile() {
        String language = config.targetLocale == null ? "pt_br" : config.targetLocale.toLowerCase().replaceAll("[^a-z0-9_-]", "_");
        return MOD_CONFIG_DIR.resolve("cache_" + language + ".json");
    }

    private static void loadCache() {
        Path cacheFile = getCacheFile();
        if (!Files.isRegularFile(cacheFile)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(cacheFile, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    TRANSLATIONS.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
        } catch (Exception exception) {
            AIItemTranslatorClient.LOGGER.warn("Não foi possível carregar o cache de traduções.", exception);
        }
    }

    private static synchronized void saveCache() throws IOException {
        Files.createDirectories(MOD_CONFIG_DIR);
        JsonObject json = new JsonObject();
        TRANSLATIONS.forEach(json::addProperty);
        try (Writer writer = Files.newBufferedWriter(getCacheFile(), StandardCharsets.UTF_8)) {
            GSON.toJson(json, writer);
        }
    }

    private static final class Config {
        public boolean enabled = true;
        public String targetLanguage = "Português do Brasil (pt-BR)";
        public String targetLocale = "pt_br";
        public String apiBaseUrl = "https://api.openai.com/v1";
        public String model = "gpt-6.1-terra";
        public String apiKey = "";
        public int batchSize = 16;

        private static Config defaults() {
            return new Config();
        }

        private Config withDefaults() {
            Config defaults = defaults();
            if (targetLanguage == null || targetLanguage.isBlank()) targetLanguage = defaults.targetLanguage;
            if (targetLocale == null || targetLocale.isBlank()) targetLocale = defaults.targetLocale;
            if (apiBaseUrl == null || apiBaseUrl.isBlank()) apiBaseUrl = defaults.apiBaseUrl;
            if (model == null || model.isBlank()) model = defaults.model;
            if (apiKey == null) apiKey = "";
            if (batchSize < 1) batchSize = defaults.batchSize;
            return this;
        }
    }
}
