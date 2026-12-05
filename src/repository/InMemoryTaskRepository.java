package repository;

import model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thread-safe Singleton in-memory implementation of {@link TaskRepository}.
 */
public final class InMemoryTaskRepository implements TaskRepository {

    private static volatile InMemoryTaskRepository instance;

    private final Map<Integer, Task> storage = new LinkedHashMap<>();
    private int nextId = 1;

    private InMemoryTaskRepository() {
    }

    public static InMemoryTaskRepository getInstance() {
        if (instance == null) {
            synchronized (InMemoryTaskRepository.class) {
                if (instance == null) {
                    instance = new InMemoryTaskRepository();
                }
            }
        }
        return instance;
    }

    @Override
    public synchronized Task save(Task task) {
        if (task == null) {
            throw new IllegalArgumentException("task must not be null");
        }
        Task toSave;
        if (task.getId() <= 0) {
            int assignedId = nextId++;
            toSave = task.toBuilder().id(assignedId).build();
        } else {
            toSave = task;
            if (task.getId() >= nextId) {
                nextId = task.getId() + 1;
            }
        }
        storage.put(toSave.getId(), toSave);
        return toSave;
    }

    @Override
    public synchronized Optional<Task> findById(int id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public synchronized List<Task> findAll() {
        return List.copyOf(storage.values());
    }

    @Override
    public synchronized List<Task> findByParentId(int parentId) {
        List<Task> result = new ArrayList<>();
        for (Task task : storage.values()) {
            if (Integer.valueOf(parentId).equals(task.getParentId())) {
                result.add(task);
            }
        }
        return List.copyOf(result);
    }

    @Override
    public synchronized boolean delete(int id) {
        return storage.remove(id) != null;
    }

    @Override
    public synchronized void clear() {
        storage.clear();
        nextId = 1;
    }
}
