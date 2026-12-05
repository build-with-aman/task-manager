package parser;

import model.Task;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Offline {@link BreakdownStrategy} that splits compound descriptions on conjunctions/commas,
 * or creates standard execution phases for single-step tasks.
 */
public class RuleBasedBreakdownStrategy implements BreakdownStrategy {

    @Override
    public List<TaskRequest> breakDown(Task parentTask) {
        String dueDateStr = parentTask.getDueDate() != null ? parentTask.getDueDate().toString() : null;
        String priorityStr = parentTask.getPriority().name();

        String source = parentTask.getDescription();
        String[] segments = source.split("(?i)\\s*(?:,|;|\\band\\b)\\s*");

        List<String> cleanSegments = new ArrayList<>();
        for (String seg : segments) {
            String trimmed = seg.trim();
            if (!trimmed.isEmpty()) {
                cleanSegments.add(trimmed);
            }
        }

        List<TaskRequest> subtasks = new ArrayList<>();
        if (cleanSegments.size() >= 2) {
            for (String clause : cleanSegments) {
                String title = Character.toUpperCase(clause.charAt(0)) + clause.substring(1);
                String description = "Subtask of '" + parentTask.getTitle() + "': " + title;
                subtasks.add(new TaskRequest(title, description, "false", dueDateStr, priorityStr));
            }
            return subtasks;
        }

        String baseTitle = parentTask.getTitle();
        subtasks.add(new TaskRequest(
                "Plan: " + baseTitle,
                "Prepare requirements and checklist for " + baseTitle,
                "false",
                dueDateStr,
                priorityStr));
        subtasks.add(new TaskRequest(
                "Execute: " + baseTitle,
                "Carry out main work for " + baseTitle,
                "false",
                dueDateStr,
                priorityStr));
        subtasks.add(new TaskRequest(
                "Review: " + baseTitle,
                "Verify completion and outcomes for " + baseTitle,
                "false",
                dueDateStr,
                priorityStr));
        return subtasks;
    }
}
