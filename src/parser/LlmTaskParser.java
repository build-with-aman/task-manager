package parser;

import exception.BadGatewayException;
import exception.FieldIssue;
import util.SimpleJson;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * LLM-backed implementation of {@link TaskParser}.
 */
public class LlmTaskParser implements TaskParser {

    private final LlmClient llmClient;

    public LlmTaskParser(LlmClient llmClient) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient must not be null");
    }

    /**
     * Builds the structured extraction prompt including the reference date.
     */
    public String buildPrompt(String text, String today) {
        return "Today's date is " + today + " (YYYY-MM-DD).\n"
                + "Extract a single task from the user's request below.\n"
                + "Reply with ONLY a valid JSON object containing exactly these keys:\n"
                + "  \"title\": concise actionable task title (non-empty string),\n"
                + "  \"description\": clear description of the task (non-empty string),\n"
                + "  \"dueDate\": resolved calendar date in YYYY-MM-DD format relative to today, or null,\n"
                + "  \"recurrence\": recurrence pattern such as \"DAILY\", \"WEEKLY\", \"MONTHLY\", \"YEARLY\", or null.\n"
                + "Do not include markdown code fences, explanations, or extra text.\n\n"
                + "User request: " + text;
    }

    @Override
    public ParsedTask parse(String text, String today) {
        String prompt = buildPrompt(text, today);
        String rawReply = LlmSupport.callClient(llmClient, prompt, "LLM task parsing");
        String cleaned = LlmSupport.stripMarkdownFence(rawReply);

        Map<String, Object> json;
        try {
            json = SimpleJson.parseObject(cleaned);
        } catch (IllegalArgumentException e) {
            throw new BadGatewayException("LLM returned malformed JSON: " + e.getMessage(), e);
        }

        String title = extractOptionalString(json, "title");
        String description = extractOptionalString(json, "description");
        String dueDate = extractOptionalString(json, "dueDate");
        String recurrence = extractOptionalString(json, "recurrence");

        return new ParsedTask(title, description, dueDate, recurrence);
    }

    private static String extractOptionalString(Map<String, Object> json, String field) {
        if (!json.containsKey(field) || json.get(field) == null) {
            return null;
        }
        Object value = json.get(field);
        if (!(value instanceof String str)) {
            throw new BadGatewayException(
                    "LLM returned wrong type for task field",
                    List.of(new FieldIssue(field, "must be a string or null")));
        }
        return str;
    }
}
