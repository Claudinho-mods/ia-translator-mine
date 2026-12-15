package dev.aitranslator;

import com.google.gson.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cliente HTTP para OpenAI, Anthropic e Ollama. */
final class AiClient {
    private static final Gson GSON = new Gson();
    private static final Pattern TOKENS =
            Pattern.compile("%(?:\\d+\\$)?[a-zA-Z%]|\\u00a7[0-9a-fk-orA-FK-OR]");
    private final Config cfg;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20)).build();

    AiClient(Config cfg) { this.cfg = cfg; }

    boolean isConfigured() {
        return switch (provider()) {
            case "ollama" -> true; // serviço local, sem chave
            case "anthropic" -> !cfg.apiKey.isBlank();
            default -> !cfg.apiKey.isBlank() || isLocalEndpoint(baseUrl());
        };
    }

    String provider() {
        return cfg.provider == null ? "openai" : cfg.provider.toLowerCase(Locale.ROOT);
    }

    Map<String, String> translate(Map<String, String> batch, String languageName)
            throws IOException, InterruptedException {
        if (batch.isEmpty()) return Map.of();
        String system = "You are a professional localizer for Minecraft: Java Edition mods. "
                + "Translate the VALUES of the JSON object from English into " + languageName + ". "
                + "Keep every JSON key unchanged. Preserve every formatting placeholder (%s, %d, %1$s, %%) "
                + "and Minecraft formatting code (§a, §l, etc.) exactly. Do not translate mod names or "
                + "proper nouns. Use natural, concise in-game terminology. Return ONLY a valid JSON object.";
        String user = GSON.toJson(batch);
        String reply = switch (provider()) {
            case "anthropic" -> callAnthropic(system, user);
            case "ollama" -> callOllama(system, user);
            default -> callOpenAi(system, user);
        };

        JsonObject parsed = extractJson(reply);
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> source : batch.entrySet()) {
            JsonElement value = parsed.get(source.getKey());
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) continue;
            String translated = value.getAsString().trim();
            if (translated.isEmpty()) continue;
            if (!tokens(source.getValue()).equals(tokens(translated))) {
                AiTranslatorMod.LOGGER.warn("Tradução descartada: placeholders/formatação divergentes em {}", source.getKey());
                continue;
            }
            result.put(source.getKey(), translated);
        }
        return result;
    }

    private String callAnthropic(String system, String user) throws IOException, InterruptedException {
        String base = cfg.baseUrl.isBlank() ? "https://api.anthropic.com" : stripSlash(cfg.baseUrl);
        String model = cfg.model.isBlank() ? "claude-3-5-haiku-latest" : cfg.model;
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("max_tokens", 4096);
        body.addProperty("system", system);
        JsonArray messages = new JsonArray();
        JsonObject message = new JsonObject();
        message.addProperty("role", "user");
        message.addProperty("content", user);
        messages.add(message);
        body.add("messages", messages);

        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/v1/messages"))
                .timeout(Duration.ofSeconds(120))
                .header("content-type", "application/json")
                .header("x-api-key", cfg.apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        JsonObject root = JsonParser.parseString(post(request)).getAsJsonObject();
        StringBuilder answer = new StringBuilder();
        for (JsonElement block : root.getAsJsonArray("content")) {
            JsonObject object = block.getAsJsonObject();
            if (object.has("text")) answer.append(object.get("text").getAsString());
        }
        return answer.toString();
    }

    private String callOpenAi(String system, String user) throws IOException, InterruptedException {
        String base = baseUrl();
        String model = cfg.model.isBlank() ? "gpt-4o-mini" : cfg.model;
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("temperature", 0.2);
        JsonArray messages = new JsonArray();
        messages.add(chat("system", system));
        messages.add(chat("user", user));
        body.add("messages", messages);

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
                .timeout(Duration.ofSeconds(120)).header("content-type", "application/json");
        if (!cfg.apiKey.isBlank()) builder.header("Authorization", "Bearer " + cfg.apiKey);
        HttpRequest request = builder.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        JsonObject root = JsonParser.parseString(post(request)).getAsJsonObject();
        return root.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString();
    }

    private String callOllama(String system, String user) throws IOException, InterruptedException {
        String base = cfg.baseUrl.isBlank() ? "http://localhost:11434" : stripSlash(cfg.baseUrl);
        String model = cfg.model.isBlank() ? "llama3.2" : cfg.model;
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("stream", false);
        JsonArray messages = new JsonArray();
        messages.add(chat("system", system));
        messages.add(chat("user", user));
        body.add("messages", messages);
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/chat"))
                .timeout(Duration.ofSeconds(180)).header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        JsonObject root = JsonParser.parseString(post(request)).getAsJsonObject();
        return root.getAsJsonObject("message").get("content").getAsString();
    }

    private static JsonObject chat(String role, String content) {
        JsonObject object = new JsonObject();
        object.addProperty("role", role);
        object.addProperty("content", content);
        return object;
    }

    private String post(HttpRequest request) throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) return response.body();
            if ((status == 429 || status >= 500) && attempt < 4) {
                Thread.sleep(1500L * attempt);
                continue;
            }
            String body = response.body() == null ? "" : response.body();
            throw new IOException("HTTP " + status + ": " +
                    (body.length() > 500 ? body.substring(0, 500) : body));
        }
    }

    private static JsonObject extractJson(String answer) throws IOException {
        if (answer == null) throw new IOException("Resposta vazia da IA");
        String cleaned = answer.trim().replaceFirst("(?s)^```(?:json)?\\s*", "")
                .replaceFirst("\\s*```$", "");
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IOException("Resposta da IA sem objeto JSON");
        try {
            return JsonParser.parseString(cleaned.substring(start, end + 1)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("JSON inválido na resposta da IA", e);
        }
    }

    private String baseUrl() {
        return cfg.baseUrl.isBlank() ? "https://api.openai.com/v1" : stripSlash(cfg.baseUrl);
    }
    private static boolean isLocalEndpoint(String url) {
        String s = url.toLowerCase(Locale.ROOT);
        return s.contains("localhost") || s.contains("127.0.0.1") || s.contains("::1");
    }
    private static List<String> tokens(String value) {
        List<String> out = new ArrayList<>();
        Matcher matcher = TOKENS.matcher(value);
        while (matcher.find()) out.add(matcher.group().toLowerCase(Locale.ROOT));
        Collections.sort(out);
        return out;
    }
    private static String stripSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
