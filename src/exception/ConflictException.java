package exception;

import java.util.List;

/**
 * Thrown when an idempotency key is reused with different request parameters (HTTP 422).
 */
public class ConflictException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String ERROR_CODE = "CONFLICT";

    public ConflictException(String message) {
        super(422, ERROR_CODE, message);
    }

    public ConflictException(String field, String issue, String message) {
        super(422, ERROR_CODE, message, List.of(new FieldIssue(field, issue)));
    }
}
