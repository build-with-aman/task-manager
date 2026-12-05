package exception;

import java.util.List;

/**
 * Thrown when a requested task resource does not exist (HTTP 404).
 */
public class NotFoundException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String ERROR_CODE = "NOT_FOUND";

    public NotFoundException(String message) {
        super(404, ERROR_CODE, message);
    }

    public NotFoundException(String field, String issue, String message) {
        super(404, ERROR_CODE, message, List.of(new FieldIssue(field, issue)));
    }
}
