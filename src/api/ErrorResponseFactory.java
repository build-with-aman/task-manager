package api;

import exception.ApiException;
import exception.FieldIssue;
import util.SimpleJson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Factory producing consistent JSON error responses across all {@link TaskApi} operations.
 */
public final class ErrorResponseFactory {

    private ErrorResponseFactory() {
    }

    /**
     * Converts a known {@link ApiException} into an {@link ApiResponse} using the standard error shape.
     */
    public static ApiResponse from(ApiException exception) {
        return buildErrorResponse(
                exception.getStatusCode(),
                exception.getErrorCode(),
                exception.getMessage(),
                exception.getDetails());
    }

    /**
     * Converts any unexpected {@link Exception} into an HTTP 500 response in the standard error shape.
     */
    public static ApiResponse from(Exception exception) {
        String message = (exception != null && exception.getMessage() != null && !exception.getMessage().isBlank())
                ? exception.getMessage()
                : "An unexpected internal error occurred";
        return buildErrorResponse(500, "INTERNAL_ERROR", message, List.of());
    }

    private static ApiResponse buildErrorResponse(
            int statusCode,
            String code,
            String message,
            List<FieldIssue> details) {
        List<Map<String, Object>> serializedDetails = new ArrayList<>();
        if (details != null) {
            for (FieldIssue issue : details) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("field", issue.getField());
                item.put("issue", issue.getIssue());
                serializedDetails.add(item);
            }
        }

        Map<String, Object> errorObj = new LinkedHashMap<>();
        errorObj.put("code", code == null ? "INTERNAL_ERROR" : code);
        errorObj.put("message", message == null ? "An error occurred" : message);
        errorObj.put("details", serializedDetails);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("error", errorObj);

        return ApiResponse.of(statusCode, SimpleJson.toPrettyJson(root));
    }
}
