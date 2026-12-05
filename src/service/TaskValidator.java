package service;

import exception.FieldIssue;
import exception.ValidationException;
import model.Priority;
import model.Task;
import model.TaskRequest;
import util.DateValidator;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates raw {@link TaskRequest} inputs and collects all field errors in a single pass.
 */
public final class TaskValidator {

    private TaskValidator() {
    }

    /**
     * Validates a {@link TaskRequest} and returns a {@link Task.Builder} populated with
     * parsed, validated fields.
     *
     * @throws ValidationException if one or more fields fail validation
     */
    public static Task.Builder validateAndBuild(TaskRequest request) {
        if (request == null) {
            throw new ValidationException("request", "must not be null");
        }

        List<FieldIssue> issues = new ArrayList<>();

        String title = request.getTitle();
        if (title == null || title.isBlank()) {
            issues.add(new FieldIssue("title", "must not be empty"));
        }

        String description = request.getDescription();
        if (description == null || description.isBlank()) {
            issues.add(new FieldIssue("description", "must not be empty"));
        }

        boolean completed = false;
        String completedRaw = request.getCompleted();
        if ("true".equals(completedRaw)) {
            completed = true;
        } else if ("false".equals(completedRaw)) {
            completed = false;
        } else {
            issues.add(new FieldIssue("completed", "must be exactly 'true' or 'false'"));
        }

        LocalDate dueDate = null;
        String dueDateRaw = request.getDueDate();
        if (dueDateRaw != null && !dueDateRaw.isBlank()) {
            try {
                dueDate = DateValidator.parseIsoDate(dueDateRaw.trim());
            } catch (IllegalArgumentException e) {
                issues.add(new FieldIssue("dueDate", e.getMessage()));
            }
        }

        Priority priority = Priority.MEDIUM;
        String priorityRaw = request.getPriority();
        if (priorityRaw == null || priorityRaw.isBlank()) {
            issues.add(new FieldIssue("priority", "must be LOW, MEDIUM, or HIGH"));
        } else {
            try {
                priority = Priority.valueOf(priorityRaw);
            } catch (IllegalArgumentException e) {
                issues.add(new FieldIssue("priority", "must be LOW, MEDIUM, or HIGH"));
            }
        }

        if (!issues.isEmpty()) {
            throw new ValidationException("Validation failed", issues);
        }

        return new Task.Builder(title.trim(), description.trim(), completed)
                .dueDate(dueDate)
                .priority(priority)
                .recurrence(request.getRecurrence());
    }
}
