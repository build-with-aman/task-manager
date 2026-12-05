package event;

import model.Task;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Event listener that maintains per-event-type counts and an ordered audit log.
 */
public class AuditTrailListener implements TaskEventListener {

    private final Map<String, Integer> eventCounts = new LinkedHashMap<>();
    private final List<String> auditLog = new ArrayList<>();

    @Override
    public synchronized void onEvent(String eventType, Task task) {
        eventCounts.put(eventType, eventCounts.getOrDefault(eventType, 0) + 1);
        auditLog.add(eventType + ":Task#" + task.getId() + "(" + task.getTitle() + ")");
    }

    public synchronized int getCount(String eventType) {
        return eventCounts.getOrDefault(eventType, 0);
    }

    public synchronized Map<String, Integer> getEventCounts() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(eventCounts));
    }

    public synchronized int getTotalEvents() {
        int total = 0;
        for (int count : eventCounts.values()) {
            total += count;
        }
        return total;
    }

    public synchronized List<String> getAuditLog() {
        return Collections.unmodifiableList(new ArrayList<>(auditLog));
    }

    public synchronized void reset() {
        eventCounts.clear();
        auditLog.clear();
    }
}
