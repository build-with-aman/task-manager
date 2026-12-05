package service;

import model.SortStrategy;
import model.Task;

import java.util.Comparator;

/**
 * Sorts tasks by numeric ID.
 */
public class IdSortStrategy implements SortStrategy {

    private final boolean ascending;

    public IdSortStrategy(boolean ascending) {
        this.ascending = ascending;
    }

    @Override
    public Comparator<Task> comparator() {
        Comparator<Task> base = Comparator.comparingInt(Task::getId);
        return ascending ? base : base.reversed();
    }
}
