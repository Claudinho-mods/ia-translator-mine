package dev.aitranslator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Lê os arquivos de idioma dos mods instalados (assets/&lt;ns&gt;/lang/en_us.json) e descobre
 * quais chaves NÃO existem no idioma de destino.
 */
final class LangScanner {
    private LangScanner() {}

    static Map<String, String> findMissing(String lang, Config cfg) {
        Map<String, String> english = new LinkedHashMap<>();
        Set<String> translated = new HashSet<>();

        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();
            boolean skip = skipMod(id, cfg);
            for (Path root : mod.getRootPaths()) {
                Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) continue;
                try (DirectoryStream<Path> namespaces = Files.newDirectoryStream(assets)) {
                    for (Path ns : namespaces) {
                        Path langDir = ns.resolve("lang");
                        if (!Files.isDirectory(langDir)) continue;
                        // chaves já traduzidas (por qualquer mod, inclusive addons de tradução)
                        readLang(langDir.resolve(lang + ".json"), (k, v) -> translated.add(k));
                        if (!skip) readLang(langDir.resolve("en_us.json"), english::putIfAbsent);
                    }
                } catch (Exception e) {
                    AiTranslatorMod.LOGGER.warn("Não foi possível ler os assets de {}: {}", id, e.toString());
                }
            }
        }

        Map<String, String> missing = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : english.entrySet()) {
            String key = e.getKey();
            String value = e.getValue();
            if (value.isBlank() || translated.contains(key) || !prefixAllowed(key, cfg)) continue;
            missing.put(key, value);
        }
        return missing;
    }

    private static boolean skipMod(String id, Config cfg) {
        return id.equals("minecraft") || id.equals("java") || id.equals("fabricloader")
                || id.equals("mixinextras") || id.equals("aitranslator") || id.startsWith("fabric")
                || cfg.ignoredMods.contains(id);
    }

    private static boolean prefixAllowed(String key, Config cfg) {
        for (String p : cfg.keyPrefixes) {
            if (p.equals("*") || key.startsWith(p)) return true;
        }
        return false;
    }

    private static void readLang(Path file, BiConsumer<String, String> sink) {
        if (!Files.isRegularFile(file)) return;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                JsonElement v = e.getValue();
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    sink.accept(e.getKey(), v.getAsString());
                }
            }
        } catch (Exception ex) {
            AiTranslatorMod.LOGGER.warn("Arquivo de idioma inválido {}: {}", file, ex.toString());
        }
    }
}
