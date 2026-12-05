package service;

import model.SortStrategy;
import model.Task;

import java.util.Comparator;

/**
 * Sorts tasks alphabetically by title (case-insensitive).
 */
public class TitleSortStrategy implements SortStrategy {

    private final boolean ascending;

    public TitleSortStrategy(boolean ascending) {
        this.ascending = ascending;
    }

    @Override
    public Comparator<Task> comparator() {
        Comparator<String> titleOrder = ascending
                ? String.CASE_INSENSITIVE_ORDER
                : String.CASE_INSENSITIVE_ORDER.reversed();
        return Comparator.comparing(Task::getTitle, titleOrder)
                .thenComparingInt(Task::getId);
    }
}
