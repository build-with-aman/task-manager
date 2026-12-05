package service;

import model.Priority;
import model.Task;
import model.TaskFilter;

import java.util.Objects;

/**
 * Filters tasks by exact {@link Priority}.
 */
public class PriorityFilter implements TaskFilter {

    private final Priority priority;

    public PriorityFilter(Priority priority) {
        this.priority = Objects.requireNonNull(priority, "priority must not be null");
    }

    @Override
    public boolean matches(Task task) {
        return task.getPriority() == priority;
    }
}
