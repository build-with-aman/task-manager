package exception;

import java.util.Collections;
import java.util.List;

/**
 * Base runtime exception for all API-level errors mapped to structured HTTP-style responses.
 */
public abstract class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int statusCode;
    private final String errorCode;
    private final List<FieldIssue> details;

    protected ApiException(int statusCode, String errorCode, String message) {
        this(statusCode, errorCode, message, List.of());
    }

    protected ApiException(int statusCode, String errorCode, String message, List<FieldIssue> details) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = details == null ? List.of() : Collections.unmodifiableList(List.copyOf(details));
    }

    protected ApiException(int statusCode, String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = List.of();
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public List<FieldIssue> getDetails() {
        return details;
    }
}
