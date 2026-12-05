package service;

import java.util.Collections;
import java.util.List;

/**
 * Result of deleting a task and any cascading subtasks.
 */
public final class DeleteResult {

    private final int deletedId;
    private final List<Integer> deletedSubtaskIds;

    public DeleteResult(int deletedId, List<Integer> deletedSubtaskIds) {
        this.deletedId = deletedId;
        this.deletedSubtaskIds = Collections.unmodifiableList(List.copyOf(deletedSubtaskIds));
    }

    public int getDeletedId() {
        return deletedId;
    }

    public List<Integer> getDeletedSubtaskIds() {
        return deletedSubtaskIds;
    }

    public int getTotalDeleted() {
        return 1 + deletedSubtaskIds.size();
    }
}
