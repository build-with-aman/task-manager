package api;

import util.SimpleJson;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable HTTP-style response returned by every {@link TaskApi} operation.
 */
public final class ApiResponse {

    private final int statusCode;
    private final String body;

    public ApiResponse(int statusCode, String body) {
        this.statusCode = statusCode;
        this.body = body == null ? "{}" : body;
    }

    public static ApiResponse ok(String jsonBody) {
        return new ApiResponse(200, jsonBody);
    }

    public static ApiResponse created(String jsonBody) {
        return new ApiResponse(201, jsonBody);
    }

    public static ApiResponse of(int statusCode, String jsonBody) {
        return new ApiResponse(statusCode, jsonBody);
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getBody() {
        return body;
    }

    public boolean isSuccess() {
        return statusCode >= 200 && statusCode < 300;
    }

    /**
     * Formats the full response (status + parsed JSON body) as pretty JSON.
     */
    public String toJson() {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("status", statusCode);
        try {
            envelope.put("body", SimpleJson.parseValue(body));
        } catch (IllegalArgumentException e) {
            envelope.put("body", body);
        }
        return SimpleJson.toPrettyJson(envelope);
    }

    @Override
    public String toString() {
        return toJson();
    }
}
