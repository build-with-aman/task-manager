package parser;

import exception.BadGatewayException;
import exception.ServiceUnavailableException;
import util.SimpleJson;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standard-library HTTP implementation of {@link LlmClient} supporting OpenAI,
 * Anthropic, and Google Gemini APIs using {@code java.net.http.HttpClient}.
 */
public class HttpLlmClient implements LlmClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private final String apiKey;
    private final String providerOverride;
    private final String modelOverride;
    private final String baseUrlOverride;
    private final HttpClient httpClient;

    public HttpLlmClient() {
        this(
                System.getenv("LLM_API_KEY"),
                System.getenv("LLM_PROVIDER"),
                System.getenv("LLM_MODEL"),
                System.getenv("LLM_BASE_URL"));
    }

    public HttpLlmClient(String apiKey) {
        this(apiKey, null, null, null);
    }

    public HttpLlmClient(String apiKey, String providerOverride, String modelOverride, String baseUrlOverride) {
        this.apiKey = apiKey;
        this.providerOverride = providerOverride;
        this.modelOverride = modelOverride;
        this.baseUrlOverride = baseUrlOverride;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
    }

    @Override
    public String complete(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ServiceUnavailableException(
                    "LLM_API_KEY",
                    "missing or blank",
                    "LLM_API_KEY environment variable is not set");
        }
        String provider = resolveProvider();
        try {
            return switch (provider) {
                case "anthropic" -> callAnthropic(prompt);
                case "gemini" -> callGemini(prompt);
                default -> callOpenAi(prompt);
            };
        } catch (ServiceUnavailableException | BadGatewayException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BadGatewayException("LLM request was interrupted", e);
        } catch (IOException e) {
            throw new BadGatewayException("Failed to reach " + provider + " provider", e);
        } catch (Exception e) {
            throw new BadGatewayException("Unexpected LLM client error: " + e.getMessage(), e);
        }
    }

    private String resolveProvider() {
        if (providerOverride != null && !providerOverride.isBlank()) {
            return providerOverride.trim().toLowerCase();
        }
        if (apiKey.startsWith("sk-ant-")) {
            return "anthropic";
        }
        if (apiKey.startsWith("AIza")) {
            return "gemini";
        }
        return "openai";
    }

    private String callOpenAi(String prompt) throws IOException, InterruptedException {
        String model = firstNonBlank(modelOverride, "gpt-4o-mini");
        String url = firstNonBlank(baseUrlOverride, "https://api.openai.com/v1/chat/completions");

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", prompt);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", List.of(message));
        payload.put("temperature", 0.1);

        Map<String, Object> body = postJson(url, payload, "Authorization", "Bearer " + apiKey);
        if (!(body.get("choices") instanceof List<?> choices) || choices.isEmpty()
                || !(choices.get(0) instanceof Map<?, ?> firstChoice)
                || !(firstChoice.get("message") instanceof Map<?, ?> msg)
                || !(msg.get("content") instanceof String text)
                || text.isBlank()) {
            throw new BadGatewayException("OpenAI response contained empty or invalid choices");
        }
        return text;
    }

    private String callAnthropic(String prompt) throws IOException, InterruptedException {
        String model = firstNonBlank(modelOverride, "claude-3-5-haiku-latest");
        String url = firstNonBlank(baseUrlOverride, "https://api.anthropic.com/v1/messages");

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", prompt);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("max_tokens", 512);
        payload.put("messages", List.of(message));

        Map<String, Object> body = postJson(
                url,
                payload,
                "x-api-key", apiKey,
                "anthropic-version", "2023-06-01");
        if (!(body.get("content") instanceof List<?> blocks) || blocks.isEmpty()
                || !(blocks.get(0) instanceof Map<?, ?> block)
                || !(block.get("text") instanceof String text)
                || text.isBlank()) {
            throw new BadGatewayException("Anthropic response contained empty or invalid content");
        }
        return text;
    }

    private String callGemini(String prompt) throws IOException, InterruptedException {
        String model = firstNonBlank(modelOverride, "gemini-2.5-flash");
        String defaultUrl = "https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent";
        String url = firstNonBlank(baseUrlOverride, defaultUrl);

        Map<String, Object> part = new LinkedHashMap<>();
        part.put("text", prompt);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("parts", List.of(part));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contents", List.of(content));

        Map<String, Object> body = postJson(url, payload, "x-goog-api-key", apiKey);
        if (!(body.get("candidates") instanceof List<?> candidates) || candidates.isEmpty()
                || !(candidates.get(0) instanceof Map<?, ?> candidate)
                || !(candidate.get("content") instanceof Map<?, ?> respContent)
                || !(respContent.get("parts") instanceof List<?> parts)
                || parts.isEmpty()
                || !(parts.get(0) instanceof Map<?, ?> firstPart)
                || !(firstPart.get("text") instanceof String text)
                || text.isBlank()) {
            throw new BadGatewayException("Gemini response contained empty or invalid text");
        }
        return text;
    }

    private Map<String, Object> postJson(String url, Map<String, Object> payload, String... headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json");
        for (int i = 0; i + 1 < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        HttpRequest request = builder
                .POST(HttpRequest.BodyPublishers.ofString(SimpleJson.toJson(payload)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw new BadGatewayException("LLM provider returned HTTP status " + status);
        }
        try {
            return SimpleJson.parseObject(response.body());
        } catch (IllegalArgumentException e) {
            throw new BadGatewayException("LLM provider returned invalid JSON payload", e);
        }
    }

    private static String firstNonBlank(String candidate, String fallback) {
        return (candidate != null && !candidate.isBlank()) ? candidate.trim() : fallback;
    }
}
