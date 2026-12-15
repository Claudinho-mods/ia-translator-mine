package dev.aitranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

final class TranslationManager {
    static final class Entry {
        String en;
        String tr;

        Entry(String en, String tr) {
            this.en = en;
            this.tr = tr;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type CACHE_TYPE = new TypeToken<Map<String, Entry>>() {}.getType();

    private final Config cfg;
    private final AiClient client;
    private final Path cacheDir = FabricLoader.getInstance().getConfigDir().resolve("ai-translator");
    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final AtomicInteger generation = new AtomicInteger();
    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AiTranslator-Worker");
        t.setDaemon(true);
        return t;
    });

    private volatile Language base;
    private volatile String currentLang;
    private boolean warnedNoKey;

    TranslationManager(Config cfg) {
        this.cfg = cfg;
        this.client = new AiClient(cfg);
    }

    /** Chamado todo tick do cliente: mantém o wrapper instalado e detecta troca de idioma. */
    void tick(Minecraft mc) {
        Language cur = Language.getInstance();
        if (!(cur instanceof AiLanguage)) { // início do jogo ou o jogo recarregou os idiomas
            base = cur;
            Language.inject(new AiLanguage(cur, store));
        }
        String wanted = resolveLanguage(mc);
        if (!wanted.equals(currentLang)) {
            currentLang = wanted;
            store.clear();
            int gen = generation.incrementAndGet();
            if (!wanted.startsWith("en_")) pool.submit(() -> run(wanted, gen));
        }
    }

    private String resolveLanguage(Minecraft mc) {
        if (!cfg.targetLanguage.equalsIgnoreCase("auto")) return cfg.targetLanguage.toLowerCase(Locale.ROOT);
        try {
            return mc.getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return "pt_br";
        }
    }

    private void run(String lang, int gen) {
        try {
            Map<String, String> missing = LangScanner.findMissing(lang, cfg);
            AiTranslatorMod.LOGGER.info("{} textos de mods sem tradução em {}. Provedor: {}",
                    missing.size(), lang, cfg.provider);
            if (missing.isEmpty()) return;

            Path cacheFile = cacheDir.resolve("cache_" + lang + ".json");
            Map<String, Entry> cache = loadCache(cacheFile);

            Map<String, String> todo = new LinkedHashMap<>();
            for (Map.Entry<String, String> m : missing.entrySet()) {
                Entry cached = cache.get(m.getKey());
                if (cached != null && cached.en != null && cached.tr != null && cached.en.equals(m.getValue())) {
                    store.put(m.getKey(), cached);
                }
                else todo.put(m.getKey(), m.getValue());
            }
            if (generation.get() != gen) return;
            refresh();
            if (todo.isEmpty()) return;

            if (!client.isConfigured()) {
                if (!warnedNoKey) {
                    warnedNoKey = true;
                    AiTranslatorMod.LOGGER.warn("{} textos pendentes, mas nenhuma chave de API configurada em config/ai-translator.json", todo.size());
                }
                return;
            }

            String langName = languageName(lang);
            List<Map.Entry<String, String>> pending = new ArrayList<>(todo.entrySet());
            if (pending.size() > cfg.maxKeysPerRun) pending = pending.subList(0, cfg.maxKeysPerRun);

            for (int i = 0; i < pending.size(); i += cfg.batchSize) {
                if (generation.get() != gen) return; // idioma mudou
                Map<String, String> batch = new LinkedHashMap<>();
                for (Map.Entry<String, String> e : pending.subList(i, Math.min(i + cfg.batchSize, pending.size()))) {
                    batch.put(e.getKey(), e.getValue());
                }
                try {
                    Map<String, String> done = client.translate(batch, langName);
                    for (Map.Entry<String, String> d : done.entrySet()) {
                        Entry entry = new Entry(batch.get(d.getKey()), d.getValue());
                        store.put(d.getKey(), entry);
                        cache.put(d.getKey(), entry);
                    }
                    saveCache(cacheFile, cache);
                    refresh();
                    AiTranslatorMod.LOGGER.info("Traduzidos {}/{} textos", Math.min(i + cfg.batchSize, pending.size()), pending.size());
                } catch (IOException e) {
                    AiTranslatorMod.LOGGER.error("Falha ao traduzir um lote (será tentado de novo na próxima execução): {}", e.toString());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            AiTranslatorMod.LOGGER.error("Erro inesperado na tradução", t);
        }
    }

    /** Instala uma nova instância de Language para invalidar o cache dos textos já renderizados. */
    private void refresh() {
        Minecraft.getInstance().execute(() -> {
            Language b = base;
            if (b != null && Language.getInstance() instanceof AiLanguage) {
                Language.inject(new AiLanguage(b, store));
            }
        });
    }

    private Map<String, Entry> loadCache(Path file) {
        try {
            if (Files.exists(file)) {
                Map<String, Entry> m = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), CACHE_TYPE);
                if (m != null) return new LinkedHashMap<>(m);
            }
        } catch (Exception e) {
            AiTranslatorMod.LOGGER.warn("Cache ilegível, será recriado: {}", e.toString());
        }
        return new LinkedHashMap<>();
    }

    private void saveCache(Path file, Map<String, Entry> cache) {
        try {
            Files.createDirectories(cacheDir);
            Files.writeString(file, GSON.toJson(cache, CACHE_TYPE), StandardCharsets.UTF_8);
        } catch (IOException e) {
            AiTranslatorMod.LOGGER.warn("Não foi possível salvar o cache: {}", e.toString());
        }
    }

    private static String languageName(String code) {
        String[] p = code.split("_");
        Locale l = p.length > 1 ? Locale.of(p[0], p[1].toUpperCase(Locale.ROOT)) : Locale.of(p[0]);
        String n = l.getDisplayName(Locale.ENGLISH);
        return n.isBlank() ? code : n + " (Minecraft language code " + code + ")";
    }
}
