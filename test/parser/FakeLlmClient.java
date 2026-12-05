package parser;

/**
 * Deterministic test double for {@link LlmClient} returning a fixed configured response
 * and tracking call counts.
 */
public class FakeLlmClient implements LlmClient {

    private final String fixedReply;
    private int callCount = 0;
    private String lastPrompt;

    public FakeLlmClient(String fixedReply) {
        this.fixedReply = fixedReply;
    }

    @Override
    public String complete(String prompt) {
        callCount++;
        lastPrompt = prompt;
        return fixedReply;
    }

    public int getCallCount() {
        return callCount;
    }

    public String getLastPrompt() {
        return lastPrompt;
    }

    public void reset() {
        callCount = 0;
        lastPrompt = null;
    }
}
