package exception;

import java.util.List;

/**
 * Thrown when the upstream LLM provider fails, times out, or returns invalid output (HTTP 502).
 */
public class BadGatewayException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String ERROR_CODE = "BAD_GATEWAY";

    public BadGatewayException(String message) {
        super(502, ERROR_CODE, message);
    }

    public BadGatewayException(String message, List<FieldIssue> details) {
        super(502, ERROR_CODE, message, details);
    }

    public BadGatewayException(String message, Throwable cause) {
        super(502, ERROR_CODE, message, cause);
    }
}
