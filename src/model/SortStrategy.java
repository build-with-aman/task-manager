package model;

import java.util.Comparator;

/**
 * Strategy interface for sorting tasks without modifying existing query logic (Open/Closed Principle).
 */
public interface SortStrategy {

    /**
     * Returns the comparator defining this sort order.
     */
    Comparator<Task> comparator();
}
