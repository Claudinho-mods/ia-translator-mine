package dev.aitranslator;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cliente HTTP mínimo para Anthropic e APIs compatíveis com OpenAI. */
final class AiClient {
    private static final Gson GSON = new Gson();
    // %s, %d, %1$s, %% e códigos de formatação §a, §l...
    private static final Pattern TOKENS = Pattern.compile("%(?:\\d+\\$)?[a-zA-Z%]|\\u00a7[0-9a-fk-orA-FK-OR]");

    private final Config cfg;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    AiClient(Config cfg) {
        this.cfg = cfg;
    }

    boolean isConfigured() {
        boolean openai = cfg.provider.equalsIgnoreCase("openai");
        boolean local = openai && !cfg.baseUrl.isBlank() && cfg.baseUrl.contains("localhost");
        return (!cfg.apiKey.isBlank() || local) && (!openai || !cfg.model.isBlank());
    }

    /** Traduz um lote (chave -> texto em inglês). Só devolve entradas válidas. */
    Map<String, String> translate(Map<String, String> batch, String languageName) throws IOException, InterruptedException {
        String system = "You are a professional localizer for Minecraft: Java Edition mods. "
                + "Translate the VALUES of the JSON object sent by the user from English into " + languageName + ". Rules: "
                + "1) Keep every key unchanged. "
                + "2) Keep format placeholders (%s, %d, %1$s, %%) and formatting codes (like \u00a7a, \u00a7l) exactly as they are. "
                + "3) Do not translate mod names, brand names or proper nouns players know in English. "
                + "4) Use the official Minecraft terminology of the target language for vanilla things (ores, mobs, materials, enchantments). "
                + "5) Keep the text short and natural, as in-game item/block names. "
                + "6) Reply with ONLY a valid JSON object with the same keys, no markdown, no explanations.";
        String user = GSON.toJson(batch);

        String reply = cfg.provider.equalsIgnoreCase("openai") ? callOpenAi(system, user) : callAnthropic(system, user);
        JsonObject parsed = extractJson(reply);

        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> src : batch.entrySet()) {
            JsonElement v = parsed.get(src.getKey());
            if (v == null || !v.isJsonPrimitive()) continue;
            String tr = v.getAsString().trim();
            if (tr.isEmpty()) continue;
            if (!tokens(src.getValue()).equals(tokens(tr))) {
                AiTranslatorMod.LOGGER.debug("Descartado (placeholders diferentes): {}", src.getKey());
                continue;
            }
            result.put(src.getKey(), tr);
        }
        return result;
    }

    private String callAnthropic(String system, String user) throws IOException, InterruptedException {
        String base = cfg.baseUrl.isBlank() ? "https://api.anthropic.com" : stripSlash(cfg.baseUrl);
        String model = cfg.model.isBlank() ? "claude-haiku-5-5" : cfg.model;

        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("max_tokens", 4096);
        body.addProperty("system", system);
        JsonArray messages = new JsonArray();
        JsonObject msg = new JsonObject();
        msg.addProperty("role", "user");
        msg.addProperty("content", user);
        messages.add(msg);
        body.add("messages", messages);

        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/v1/messages"))
                .timeout(Duration.ofSeconds(90))
                .header("content-type", "application/json")
                .header("x-api-key", cfg.apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
                .build();

        JsonObject root = JsonParser.parseString(post(req)).getAsJsonObject();
        StringBuilder sb = new StringBuilder();
        for (JsonElement block : root.getAsJsonArray("content")) {
            JsonObject o = block.getAsJsonObject();
            if (o.has("text")) sb.append(o.get("text").getAsString());
        }
        return sb.toString();
    }

    private String callOpenAi(String system, String user) throws IOException, InterruptedException {
        String base = cfg.baseUrl.isBlank() ? "https://api.openai.com/v1" : stripSlash(cfg.baseUrl);

        JsonObject body = new JsonObject();
        body.addProperty("model", cfg.model);
        body.addProperty("temperature", 0.2);
        JsonArray messages = new JsonArray();
        messages.add(chat("system", system));
        messages.add(chat("user", user));
        body.add("messages", messages);

        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
                .timeout(Duration.ofSeconds(90))
                .header("content-type", "application/json");
        if (!cfg.apiKey.isBlank()) b.header("Authorization", "Bearer " + cfg.apiKey);
        HttpRequest req = b.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();

        JsonObject root = JsonParser.parseString(post(req)).getAsJsonObject();
        return root.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString();
    }

    private static JsonObject chat(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private String post(HttpRequest req) throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            int code = r.statusCode();
            if (code >= 200 && code < 300) return r.body();
            if ((code == 429 || code >= 500) && attempt < 4) {
                Thread.sleep(2000L << attempt);
                continue;
            }
            String b = r.body();
            throw new IOException("HTTP " + code + ": " + (b.length() > 300 ? b.substring(0, 300) : b));
        }
    }

    private static JsonObject extractJson(String text) throws IOException {
        int a = text.indexOf('{');
        int b = text.lastIndexOf('}');
        if (a < 0 || b <= a) throw new IOException("Resposta da IA sem JSON");
        try {
            return JsonParser.parseString(text.substring(a, b + 1)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("JSON inválido na resposta da IA", e);
        }
    }

    private static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = TOKENS.matcher(s);
        while (m.find()) out.add(m.group().toLowerCase(Locale.ROOT));
        Collections.sort(out);
        return out;
    }

    private static String stripSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
