package service;

import event.TaskEventListener;
import exception.BadGatewayException;
import exception.ConflictException;
import exception.FieldIssue;
import exception.NotFoundException;
import exception.ServiceUnavailableException;
import exception.ValidationException;
import model.PagedResult;
import model.SortStrategy;
import model.Task;
import model.TaskFilter;
import model.TaskQuery;
import model.TaskRequest;
import parser.BreakdownStrategy;
import parser.ParsedTask;
import parser.ParserFactory;
import parser.TaskParser;
import repository.IdempotencyStore;
import repository.TaskRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Core business logic for task CRUD, AI parsing, subtask breakdown,
 * idempotency enforcement, querying, and event publishing.
 */
public class TaskService {

    private final TaskRepository repository;
    private final TaskParser taskParser;
    private final BreakdownStrategy breakdownStrategy;
    private final IdempotencyStore idempotencyStore;
    private final Supplier<LocalDate> todaySupplier;
    private final List<TaskEventListener> listeners = new CopyOnWriteArrayList<>();

    public TaskService(TaskRepository repository) {
        this(
                repository,
                ParserFactory.createTaskParser(),
                ParserFactory.createBreakdownStrategy(),
                IdempotencyStore.getInstance(),
                LocalDate::now);
    }

    public TaskService(
            TaskRepository repository,
            TaskParser taskParser,
            BreakdownStrategy breakdownStrategy) {
        this(
                repository,
                taskParser,
                breakdownStrategy,
                IdempotencyStore.getInstance(),
                LocalDate::now);
    }

    public TaskService(
            TaskRepository repository,
            TaskParser taskParser,
            BreakdownStrategy breakdownStrategy,
            IdempotencyStore idempotencyStore,
            Supplier<LocalDate> todaySupplier) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.taskParser = Objects.requireNonNull(taskParser, "taskParser must not be null");
        this.breakdownStrategy = Objects.requireNonNull(breakdownStrategy, "breakdownStrategy must not be null");
        this.idempotencyStore = Objects.requireNonNull(idempotencyStore, "idempotencyStore must not be null");
        this.todaySupplier = Objects.requireNonNull(todaySupplier, "todaySupplier must not be null");
    }

    public void addListener(TaskEventListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(TaskEventListener listener) {
        listeners.remove(listener);
    }

    public Task createTask(TaskRequest request) {
        return createTask(request, null);
    }

    public Task createTask(TaskRequest request, String idempotencyKey) {
        return executeIdempotent(
                idempotencyKey,
                fingerprintCreateTask(request),
                201,
                () -> doCreateTask(request));
    }

    private Task doCreateTask(TaskRequest request) {
        Task.Builder builder = TaskValidator.validateAndBuild(request);
        Task saved = repository.save(builder.build());
        notifyListeners(TaskEventListener.EVENT_CREATED, saved);
        return saved;
    }

    public Task getTask(int id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "id",
                        "task not found",
                        "Task with id " + id + " was not found"));
    }

    public List<Task> listTasks() {
        return repository.findAll();
    }

    public PagedResult queryTasks(TaskQuery query) {
        TaskQuery q = query == null ? new TaskQuery.Builder().build() : query;
        validateQueryPagination(q);

        List<TaskFilter> filters = buildFilters(q);
        List<Task> matching = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (matchesAll(task, filters)) {
                matching.add(task);
            }
        }

        SortStrategy sortStrategy = q.getSortStrategy() != null
                ? q.getSortStrategy()
                : new IdSortStrategy(true);
        matching.sort(sortStrategy.comparator());

        int totalItems = matching.size();
        int pageSize = q.getPageSize();
        int page = q.getPage();
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / pageSize);

        int fromIndex = (page - 1) * pageSize;
        List<Task> pageItems;
        if (fromIndex >= totalItems) {
            pageItems = List.of();
        } else {
            int toIndex = Math.min(fromIndex + pageSize, totalItems);
            pageItems = List.copyOf(matching.subList(fromIndex, toIndex));
        }

        return new PagedResult(pageItems, page, pageSize, totalItems, totalPages);
    }

    public Task updateTask(int id, TaskRequest request) {
        Task existing = getTask(id);
        Task builtFromRequest = TaskValidator.validateAndBuild(request).build();

        Task updated = new Task.Builder(
                builtFromRequest.getTitle(),
                builtFromRequest.getDescription(),
                builtFromRequest.isCompleted())
                .id(existing.getId())
                .dueDate(builtFromRequest.getDueDate())
                .priority(builtFromRequest.getPriority())
                .recurrence(builtFromRequest.getRecurrence())
                .parentId(existing.getParentId())
                .createdAt(existing.getCreatedAt())
                .updatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                .build();

        Task saved = repository.save(updated);
        notifyListeners(TaskEventListener.EVENT_UPDATED, saved);
        if (!existing.isCompleted() && saved.isCompleted()) {
            notifyListeners(TaskEventListener.EVENT_COMPLETED, saved);
        }
        return saved;
    }

    public Task completeTask(int id) {
        Task existing = getTask(id);
        if (existing.isCompleted()) {
            return existing;
        }
        Task completed = new Task.Builder(existing.getTitle(), existing.getDescription(), true)
                .id(existing.getId())
                .dueDate(existing.getDueDate())
                .priority(existing.getPriority())
                .recurrence(existing.getRecurrence())
                .parentId(existing.getParentId())
                .createdAt(existing.getCreatedAt())
                .updatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                .build();

        Task saved = repository.save(completed);
        notifyListeners(TaskEventListener.EVENT_COMPLETED, saved);
        return saved;
    }

    public DeleteResult deleteTask(int id) {
        Task existing = getTask(id);
        List<Task> subtasks = repository.findByParentId(id);
        List<Integer> deletedSubtaskIds = new ArrayList<>();
        for (Task subtask : subtasks) {
            if (repository.delete(subtask.getId())) {
                deletedSubtaskIds.add(subtask.getId());
                notifyListeners(TaskEventListener.EVENT_DELETED, subtask);
            }
        }
        repository.delete(existing.getId());
        notifyListeners(TaskEventListener.EVENT_DELETED, existing);
        return new DeleteResult(existing.getId(), deletedSubtaskIds);
    }

    public Task createTaskFromText(String text) {
        return createTaskFromText(text, null);
    }

    public Task createTaskFromText(String text, String idempotencyKey) {
        if (text == null || text.isBlank()) {
            throw new ValidationException("text", "must not be empty");
        }
        return executeIdempotent(
                idempotencyKey,
                fingerprintCreateFromText(text),
                201,
                () -> doCreateTaskFromText(text));
    }

    private Task doCreateTaskFromText(String text) {
        String today = todaySupplier.get().toString();
        ParsedTask parsed;
        try {
            parsed = taskParser.parse(text, today);
        } catch (ServiceUnavailableException | BadGatewayException e) {
            throw e;
        } catch (Exception e) {
            throw new BadGatewayException("Task parser failed: " + e.getMessage(), e);
        }

        if (parsed == null) {
            throw new BadGatewayException("Task parser returned null");
        }

        TaskRequest candidate = new TaskRequest(
                parsed.getTitle(),
                parsed.getDescription(),
                "false",
                parsed.getDueDate(),
                "MEDIUM",
                parsed.getRecurrence());

        Task.Builder builder;
        try {
            builder = TaskValidator.validateAndBuild(candidate);
        } catch (ValidationException e) {
            throw new BadGatewayException("Parser produced invalid task output", e.getDetails());
        }

        Task saved = repository.save(builder.build());
        notifyListeners(TaskEventListener.EVENT_CREATED, saved);
        return saved;
    }

    public Task createSubtask(int parentId, TaskRequest request) {
        Task parent = getTask(parentId);
        if (parent.getParentId() != null) {
            throw new ValidationException(
                    "parentId",
                    "a subtask cannot have subtasks of its own");
        }
        Task.Builder builder = TaskValidator.validateAndBuild(request);
        builder.parentId(parentId);
        Task saved = repository.save(builder.build());
        notifyListeners(TaskEventListener.EVENT_CREATED, saved);
        return saved;
    }

    public List<Task> listSubtasks(int parentId) {
        getTask(parentId);
        return repository.findByParentId(parentId);
    }

    public List<Task> breakDownTask(int id) {
        return breakDownTask(id, null);
    }

    public List<Task> breakDownTask(int id, String idempotencyKey) {
        return executeIdempotent(
                idempotencyKey,
                fingerprintBreakdown(id),
                201,
                () -> doBreakDownTask(id));
    }

    @SuppressWarnings("unchecked")
    private <T> T executeIdempotent(
            String idempotencyKey,
            String fingerprint,
            int statusCode,
            Supplier<T> action) {
        String key = normalizeKey(idempotencyKey);
        if (key == null) {
            return action.get();
        }
        synchronized (idempotencyStore.lockFor(key)) {
            Optional<IdempotencyStore.IdempotencyRecord> existing = idempotencyStore.find(key);
            if (existing.isPresent()) {
                IdempotencyStore.IdempotencyRecord record = existing.get();
                if (!record.getFingerprint().equals(fingerprint)) {
                    throw new ConflictException(
                            "idempotencyKey",
                            "key already used with a different request",
                            "Idempotency key '" + key + "' cannot be reused for a different request");
                }
                return (T) record.getResponse();
            }
            T result = action.get();
            idempotencyStore.store(key, fingerprint, statusCode, result);
            return result;
        }
    }

    private List<Task> doBreakDownTask(int id) {
        Task parent = getTask(id);
        if (parent.getParentId() != null) {
            throw new ValidationException(
                    "id",
                    "a subtask cannot be broken down into further subtasks");
        }

        List<TaskRequest> candidates;
        try {
            candidates = breakdownStrategy.breakDown(parent);
        } catch (ServiceUnavailableException | BadGatewayException e) {
            throw e;
        } catch (Exception e) {
            throw new BadGatewayException("Breakdown strategy failed: " + e.getMessage(), e);
        }

        if (candidates == null || candidates.isEmpty()) {
            throw new BadGatewayException("Breakdown strategy produced no subtasks");
        }

        // Validate every generated subtask before persisting any of them
        List<Task.Builder> validatedBuilders = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            TaskRequest candidate = candidates.get(i);
            try {
                Task.Builder builder = TaskValidator.validateAndBuild(candidate);
                builder.parentId(id);
                validatedBuilders.add(builder);
            } catch (ValidationException e) {
                throw new BadGatewayException(
                        "Breakdown item " + (i + 1) + " failed validation; no subtasks were saved",
                        e.getDetails());
            }
        }

        List<Task> savedSubtasks = new ArrayList<>();
        for (Task.Builder builder : validatedBuilders) {
            Task saved = repository.save(builder.build());
            notifyListeners(TaskEventListener.EVENT_CREATED, saved);
            savedSubtasks.add(saved);
        }
        return List.copyOf(savedSubtasks);
    }

    private void notifyListeners(String eventType, Task task) {
        for (TaskEventListener listener : listeners) {
            listener.onEvent(eventType, task);
        }
    }

    private static void validateQueryPagination(TaskQuery query) {
        List<FieldIssue> issues = new ArrayList<>();
        if (query.getPage() < 1) {
            issues.add(new FieldIssue("page", "must be greater than or equal to 1"));
        }
        if (query.getPageSize() < 1) {
            issues.add(new FieldIssue("pageSize", "must be greater than or equal to 1"));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException("Validation failed", issues);
        }
    }

    private static List<TaskFilter> buildFilters(TaskQuery query) {
        List<TaskFilter> filters = new ArrayList<>();
        if (query.getCompleted() != null) {
            filters.add(new CompletedFilter(query.getCompleted()));
        }
        if (query.getPriority() != null) {
            filters.add(new PriorityFilter(query.getPriority()));
        }
        if (query.getSearch() != null && !query.getSearch().isBlank()) {
            filters.add(new SearchFilter(query.getSearch()));
        }
        if (query.getDueAfter() != null || query.getDueBefore() != null) {
            filters.add(new DueDateFilter(query.getDueAfter(), query.getDueBefore()));
        }
        if (query.isTopLevelOnly()) {
            filters.add(new ParentIdFilter(null, true));
        } else if (query.getParentId() != null) {
            filters.add(new ParentIdFilter(query.getParentId(), false));
        }
        filters.addAll(query.getCustomFilters());
        return filters;
    }

    private static boolean matchesAll(Task task, List<TaskFilter> filters) {
        for (TaskFilter filter : filters) {
            if (!filter.matches(task)) {
                return false;
            }
        }
        return true;
    }

    private static String normalizeKey(String key) {
        return (key == null || key.isBlank()) ? null : key.trim();
    }

    private static String fingerprintCreateTask(TaskRequest request) {
        if (request == null) {
            return "CREATE_TASK|null";
        }
        return "CREATE_TASK|"
                + lenPrefix(request.getTitle())
                + lenPrefix(request.getDescription())
                + lenPrefix(request.getCompleted())
                + lenPrefix(request.getDueDate())
                + lenPrefix(request.getPriority())
                + lenPrefix(request.getRecurrence());
    }

    private static String fingerprintCreateFromText(String text) {
        return "CREATE_FROM_TEXT|" + lenPrefix(text);
    }

    private static String fingerprintBreakdown(int parentId) {
        return "BREAKDOWN_TASK|" + parentId;
    }

    private static String lenPrefix(String value) {
        if (value == null) {
            return "null;";
        }
        return value.length() + ":" + value + ";";
    }
}
