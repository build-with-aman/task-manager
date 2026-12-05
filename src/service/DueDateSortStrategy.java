package service;

import model.SortStrategy;
import model.Task;

import java.time.LocalDate;
import java.util.Comparator;

/**
 * Sorts tasks by due date, always placing tasks without a due date last.
 */
public class DueDateSortStrategy implements SortStrategy {

    private final boolean ascending;

    public DueDateSortStrategy(boolean ascending) {
        this.ascending = ascending;
    }

    @Override
    public Comparator<Task> comparator() {
        Comparator<LocalDate> dateOrder = ascending
                ? Comparator.naturalOrder()
                : Comparator.reverseOrder();
        return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(dateOrder))
                .thenComparingInt(Task::getId);
    }
}
