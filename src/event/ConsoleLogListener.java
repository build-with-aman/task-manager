package event;

import model.Task;

/**
 * Event listener that logs task lifecycle notifications to standard output.
 */
public class ConsoleLogListener implements TaskEventListener {

    @Override
    public void onEvent(String eventType, Task task) {
        System.out.println("[EVENT] " + eventType + " -> Task #" + task.getId() + ": " + task.getTitle());
    }
}
