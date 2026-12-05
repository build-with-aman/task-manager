package parser;

/**
 * Minimal abstraction over an LLM text completion provider.
 */
public interface LlmClient {

    /**
     * Sends a prompt to the model and returns the raw text response.
     */
    String complete(String prompt);
}
