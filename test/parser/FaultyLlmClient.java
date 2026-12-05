package parser;

/**
 * Configurable {@link LlmClient} test double simulating upstream provider failures
 * and malformed model responses.
 */
public class FaultyLlmClient implements LlmClient {

    public enum FailureMode {
        EMPTY_TITLE,
        EMPTY_DESCRIPTION,
        IMPOSSIBLE_DATE,
        WRONG_TYPE,
        MALFORMED_JSON,
        THROWS_EXCEPTION,
        PARTIAL_INVALID_BREAKDOWN,
        MALFORMED_BREAKDOWN
    }

    private final FailureMode mode;
    private int callCount = 0;

    public FaultyLlmClient(FailureMode mode) {
        this.mode = mode;
    }

    @Override
    public String complete(String prompt) {
        callCount++;
        return switch (mode) {
            case EMPTY_TITLE ->
                    "{\"title\": \"\", \"description\": \"Valid description\", \"dueDate\": \"2026-12-20\", \"recurrence\": null}";
            case EMPTY_DESCRIPTION ->
                    "{\"title\": \"Valid title\", \"description\": \"   \", \"dueDate\": \"2026-12-20\", \"recurrence\": null}";
            case IMPOSSIBLE_DATE ->
                    "{\"title\": \"Valid title\", \"description\": \"Valid description\", \"dueDate\": \"2026-02-30\", \"recurrence\": null}";
            case WRONG_TYPE ->
                    "{\"title\": 12345, \"description\": \"Valid description\", \"dueDate\": null, \"recurrence\": null}";
            case MALFORMED_JSON ->
                    "Sure! Here is the task: title=Pay rent, dueDate=2027-01-01";
            case THROWS_EXCEPTION ->
                    throw new RuntimeException("Simulated upstream LLM timeout");
            case PARTIAL_INVALID_BREAKDOWN ->
                    "Step 1|Valid first subtask\n|Second subtask has empty title\nStep 3|Valid third subtask";
            case MALFORMED_BREAKDOWN ->
                    "1. First item without pipe delimiter\n2. Second item without pipe";
        };
    }

    public int getCallCount() {
        return callCount;
    }
}
