package repository;

import model.Task;

import java.util.List;
import java.util.Optional;

/**
 * Persistence abstraction for storing and retrieving tasks (Dependency Inversion Principle).
 */
public interface TaskRepository {

    Task save(Task task);

    Optional<Task> findById(int id);

    List<Task> findAll();

    List<Task> findByParentId(int parentId);

    boolean delete(int id);

    void clear();
}
