package model;

/**
 * Strategy interface for filtering tasks without modifying existing query logic (Open/Closed Principle).
 */
public interface TaskFilter {

    /**
     * Returns true if the given task satisfies this filter criterion.
     */
    boolean matches(Task task);
}
