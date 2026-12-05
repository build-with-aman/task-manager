package api;

import exception.ApiException;
import model.PagedResult;
import model.Task;
import model.TaskQuery;
import model.TaskRequest;
import service.DeleteResult;
import service.TaskService;
import util.SimpleJson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Public REST-style entry point returning {@link ApiResponse} envelopes for all task operations.
 */
public class TaskApi {

    private final TaskService taskService;

    public TaskApi(TaskService taskService) {
        this.taskService = Objects.requireNonNull(taskService, "taskService must not be null");
    }

    public ApiResponse createTask(TaskRequest request) {
        return createTask(request, null);
    }

    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        return execute(() -> {
            Task created = taskService.createTask(request, idempotencyKey);
            return ApiResponse.created(SimpleJson.toPrettyJson(taskToMap(created)));
        });
    }

    public ApiResponse getTask(int id) {
        return execute(() -> {
            Task task = taskService.getTask(id);
            return ApiResponse.ok(SimpleJson.toPrettyJson(taskToMap(task)));
        });
    }

    public ApiResponse listTasks() {
        return execute(() -> {
            List<Task> tasks = taskService.listTasks();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tasks", tasksToList(tasks));
            body.put("count", tasks.size());
            return ApiResponse.ok(SimpleJson.toPrettyJson(body));
        });
    }

    public ApiResponse queryTasks(TaskQuery query) {
        return execute(() -> {
            PagedResult result = taskService.queryTasks(query);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("items", tasksToList(result.getItems()));
            body.put("page", result.getPage());
            body.put("pageSize", result.getPageSize());
            body.put("totalItems", result.getTotalItems());
            body.put("totalPages", result.getTotalPages());
            return ApiResponse.ok(SimpleJson.toPrettyJson(body));
        });
    }

    public ApiResponse updateTask(int id, TaskRequest request) {
        return execute(() -> {
            Task updated = taskService.updateTask(id, request);
            return ApiResponse.ok(SimpleJson.toPrettyJson(taskToMap(updated)));
        });
    }

    public ApiResponse completeTask(int id) {
        return execute(() -> {
            Task completed = taskService.completeTask(id);
            return ApiResponse.ok(SimpleJson.toPrettyJson(taskToMap(completed)));
        });
    }

    public ApiResponse deleteTask(int id) {
        return execute(() -> {
            DeleteResult result = taskService.deleteTask(id);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("deletedId", result.getDeletedId());
            body.put("deletedSubtaskIds", result.getDeletedSubtaskIds());
            body.put("totalDeleted", result.getTotalDeleted());
            return ApiResponse.ok(SimpleJson.toPrettyJson(body));
        });
    }

    public ApiResponse createTaskFromText(String text) {
        return createTaskFromText(text, null);
    }

    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        return execute(() -> {
            Task created = taskService.createTaskFromText(text, idempotencyKey);
            return ApiResponse.created(SimpleJson.toPrettyJson(taskToMap(created)));
        });
    }

    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        return execute(() -> {
            Task subtask = taskService.createSubtask(parentId, request);
            return ApiResponse.created(SimpleJson.toPrettyJson(taskToMap(subtask)));
        });
    }

    public ApiResponse listSubtasks(int parentId) {
        return execute(() -> {
            List<Task> subtasks = taskService.listSubtasks(parentId);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("parentId", parentId);
            body.put("subtasks", tasksToList(subtasks));
            body.put("count", subtasks.size());
            return ApiResponse.ok(SimpleJson.toPrettyJson(body));
        });
    }

    public ApiResponse breakDownTask(int id) {
        return breakDownTask(id, null);
    }

    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        return execute(() -> {
            List<Task> subtasks = taskService.breakDownTask(id, idempotencyKey);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("parentId", id);
            body.put("subtasks", tasksToList(subtasks));
            body.put("count", subtasks.size());
            return ApiResponse.created(SimpleJson.toPrettyJson(body));
        });
    }

    private static ApiResponse execute(Supplier<ApiResponse> action) {
        try {
            return action.get();
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return ErrorResponseFactory.from(e);
        }
    }

    private static List<Map<String, Object>> tasksToList(List<Task> tasks) {
        List<Map<String, Object>> items = new ArrayList<>(tasks.size());
        for (Task task : tasks) {
            items.add(taskToMap(task));
        }
        return items;
    }

    private static Map<String, Object> taskToMap(Task task) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", task.getId());
        map.put("title", task.getTitle());
        map.put("description", task.getDescription());
        map.put("completed", task.isCompleted());
        map.put("dueDate", task.getDueDate() != null ? task.getDueDate().toString() : null);
        map.put("priority", task.getPriority().name());
        map.put("recurrence", task.getRecurrence());
        map.put("parentId", task.getParentId());
        map.put("createdAt", task.getCreatedAt().toString());
        map.put("updatedAt", task.getUpdatedAt().toString());
        return map;
    }
}
