package exception;

import java.util.List;

/**
 * Thrown when input validation fails (HTTP 400).
 */
public class ValidationException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String ERROR_CODE = "VALIDATION_ERROR";

    public ValidationException(String message, List<FieldIssue> details) {
        super(400, ERROR_CODE, message, details);
    }

    public ValidationException(String field, String issue) {
        super(400, ERROR_CODE, "Validation failed", List.of(new FieldIssue(field, issue)));
    }
}
