package service;

import model.Task;
import model.TaskFilter;

/**
 * Filters tasks by completion state.
 */
public class CompletedFilter implements TaskFilter {

    private final boolean completed;

    public CompletedFilter(boolean completed) {
        this.completed = completed;
    }

    @Override
    public boolean matches(Task task) {
        return task.isCompleted() == completed;
    }
}
