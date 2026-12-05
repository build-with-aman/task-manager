package event;

import model.Task;

/**
 * Observer interface for reacting to task lifecycle events emitted by {@code TaskService}.
 */
public interface TaskEventListener {

    String EVENT_CREATED = "CREATED";
    String EVENT_UPDATED = "UPDATED";
    String EVENT_COMPLETED = "COMPLETED";
    String EVENT_DELETED = "DELETED";

    void onEvent(String eventType, Task task);
}
