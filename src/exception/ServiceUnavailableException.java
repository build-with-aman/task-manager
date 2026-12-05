package exception;

import java.util.List;

/**
 * Thrown when required external configuration such as LLM_API_KEY is missing (HTTP 503).
 */
public class ServiceUnavailableException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String ERROR_CODE = "SERVICE_UNAVAILABLE";

    public ServiceUnavailableException(String message) {
        super(503, ERROR_CODE, message);
    }

    public ServiceUnavailableException(String field, String issue, String message) {
        super(503, ERROR_CODE, message, List.of(new FieldIssue(field, issue)));
    }
}
