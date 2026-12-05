package parser;

import exception.BadGatewayException;
import exception.ServiceUnavailableException;

/**
 * Shared package-private helpers for LLM-backed parsers and breakdown strategies.
 */
final class LlmSupport {

    private LlmSupport() {
    }

    static String callClient(LlmClient client, String prompt, String context) {
        String rawReply;
        try {
            rawReply = client.complete(prompt);
        } catch (ServiceUnavailableException | BadGatewayException e) {
            throw e;
        } catch (Exception e) {
            throw new BadGatewayException(context + " failed: " + e.getMessage(), e);
        }
        if (rawReply == null || rawReply.isBlank()) {
            throw new BadGatewayException(context + " returned an empty response");
        }
        return rawReply;
    }

    static String stripMarkdownFence(String text) {
        String trimmed = text.trim();
        if (!trimmed.startsWith("```")) {
            return trimmed;
        }
        int firstNewline = trimmed.indexOf('\n');
        int lastFence = trimmed.lastIndexOf("```");
        if (firstNewline > 0 && lastFence > firstNewline) {
            return trimmed.substring(firstNewline + 1, lastFence).trim();
        }
        return trimmed;
    }
}
