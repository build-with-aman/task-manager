package service;

import model.SortStrategy;
import model.Task;

import java.util.Comparator;

/**
 * Sorts tasks by priority ({@code LOW < MEDIUM < HIGH} when ascending; {@code HIGH} first when descending).
 */
public class PrioritySortStrategy implements SortStrategy {

    private final boolean ascending;

    public PrioritySortStrategy(boolean ascending) {
        this.ascending = ascending;
    }

    @Override
    public Comparator<Task> comparator() {
        Comparator<Task> byPriority = Comparator.comparingInt(t -> t.getPriority().ordinal());
        if (!ascending) {
            byPriority = byPriority.reversed();
        }
        return byPriority.thenComparingInt(Task::getId);
    }
}
