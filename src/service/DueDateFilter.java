package service;

import model.Task;
import model.TaskFilter;

import java.time.LocalDate;

/**
 * Filters tasks whose due date falls within an optional inclusive date range.
 */
public class DueDateFilter implements TaskFilter {

    private final LocalDate dueAfter;
    private final LocalDate dueBefore;

    public DueDateFilter(LocalDate dueAfter, LocalDate dueBefore) {
        this.dueAfter = dueAfter;
        this.dueBefore = dueBefore;
    }

    @Override
    public boolean matches(Task task) {
        LocalDate dueDate = task.getDueDate();
        if (dueDate == null) {
            return false;
        }
        if (dueAfter != null && dueDate.isBefore(dueAfter)) {
            return false;
        }
        if (dueBefore != null && dueDate.isAfter(dueBefore)) {
            return false;
        }
        return true;
    }
}
