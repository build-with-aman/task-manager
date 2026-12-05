package service;

import model.Task;
import model.TaskFilter;

import java.util.Objects;

/**
 * Filters tasks by parent task ID or restricts results to top-level tasks only.
 */
public class ParentIdFilter implements TaskFilter {

    private final Integer parentId;
    private final boolean topLevelOnly;

    public ParentIdFilter(Integer parentId, boolean topLevelOnly) {
        this.parentId = parentId;
        this.topLevelOnly = topLevelOnly;
    }

    @Override
    public boolean matches(Task task) {
        if (topLevelOnly) {
            return task.getParentId() == null;
        }
        return Objects.equals(task.getParentId(), parentId);
    }
}
