package exception;

import java.util.Objects;

/**
 * Immutable field-level error detail included inside API error responses.
 */
public final class FieldIssue {

    private final String field;
    private final String issue;

    public FieldIssue(String field, String issue) {
        this.field = Objects.requireNonNull(field, "field must not be null");
        this.issue = Objects.requireNonNull(issue, "issue must not be null");
    }

    public String getField() {
        return field;
    }

    public String getIssue() {
        return issue;
    }
}
