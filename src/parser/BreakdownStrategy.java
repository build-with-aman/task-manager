package parser;

import model.Task;
import model.TaskRequest;

import java.util.List;

/**
 * Strategy interface for breaking a parent task into unvalidated subtask requests.
 */
public interface BreakdownStrategy {

    /**
     * Produces subtask requests for the given parent task.
     */
    List<TaskRequest> breakDown(Task parentTask);
}
