package parser;

import exception.BadGatewayException;
import model.Task;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * LLM-backed {@link BreakdownStrategy} that requests pipe-delimited {@code title|description} lines.
 */
public class LlmBreakdownStrategy implements BreakdownStrategy {

    private final LlmClient llmClient;

    public LlmBreakdownStrategy(LlmClient llmClient) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient must not be null");
    }

    /**
     * Builds the breakdown prompt instructing the model to emit one {@code title|description} per line.
     */
    public String buildPrompt(Task parentTask) {
        String due = parentTask.getDueDate() != null ? parentTask.getDueDate().toString() : "none";
        return "Break the following task into 2 to 5 concrete, actionable subtasks.\n"
                + "Reply with ONLY one subtask per line in the exact format:\n"
                + "title|description\n"
                + "Rules:\n"
                + "- Do not add bullet points, numbers, headings, or markdown code blocks.\n"
                + "- Each line must contain exactly one '|' separator.\n"
                + "- Both title and description must be non-empty.\n\n"
                + "Parent Task Title: " + parentTask.getTitle() + "\n"
                + "Parent Task Description: " + parentTask.getDescription() + "\n"
                + "Parent Due Date: " + due + "\n"
                + "Parent Priority: " + parentTask.getPriority().name();
    }

    @Override
    public List<TaskRequest> breakDown(Task parentTask) {
        String prompt = buildPrompt(parentTask);
        String rawReply = LlmSupport.callClient(llmClient, prompt, "LLM breakdown request");
        String cleaned = LlmSupport.stripMarkdownFence(rawReply);

        String dueDateStr = parentTask.getDueDate() != null ? parentTask.getDueDate().toString() : null;
        String priorityStr = parentTask.getPriority().name();

        List<TaskRequest> requests = new ArrayList<>();
        for (String line : cleaned.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split("\\|", -1);
            if (parts.length != 2) {
                throw new BadGatewayException("LLM breakdown line must use 'title|description' format");
            }
            requests.add(new TaskRequest(
                    parts[0].trim(),
                    parts[1].trim(),
                    "false",
                    dueDateStr,
                    priorityStr));
        }

        if (requests.isEmpty()) {
            throw new BadGatewayException("LLM breakdown produced zero subtasks");
        }
        return requests;
    }
}
