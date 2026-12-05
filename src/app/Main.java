package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.ConsoleLogListener;
import model.Priority;
import model.SortStrategy;
import model.Task;
import model.TaskQuery;
import model.TaskRequest;
import parser.ParserFactory;
import repository.IdempotencyStore;
import repository.InMemoryTaskRepository;
import repository.TaskRepository;
import service.DueDateSortStrategy;
import service.IdSortStrategy;
import service.PrioritySortStrategy;
import service.TaskService;
import service.TitleSortStrategy;
import util.DateValidator;
import util.SimpleJson;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Application entry point supporting both a non-interactive end-to-end showcase
 * (default) and a live interactive terminal CLI ({@code --interactive} / {@code -i}).
 */
public class Main {

    public static void main(String[] args) throws IOException {
        System.out.println("Task Manager started");

        boolean interactive = false;
        for (String arg : args) {
            if ("--interactive".equalsIgnoreCase(arg) || "-i".equalsIgnoreCase(arg)) {
                interactive = true;
                break;
            }
        }

        if (interactive) {
            runInteractiveCli();
        } else {
            runShowcase();
            System.out.println("\nTip: run with --interactive (-i) to use the live Task Manager CLI.");
        }
    }

    private static void runInteractiveCli() throws IOException {
        TaskRepository repository = InMemoryTaskRepository.getInstance();
        repository.clear();
        IdempotencyStore.getInstance().clear();

        ParserFactory.Mode mode = ParserFactory.hasApiKey()
                ? ParserFactory.Mode.LLM
                : ParserFactory.Mode.RULE_BASED;

        TaskService service = new TaskService(
                repository,
                ParserFactory.createTaskParser(mode),
                ParserFactory.createBreakdownStrategy(mode));

        ConsoleLogListener consoleListener = new ConsoleLogListener();
        AuditTrailListener auditListener = new AuditTrailListener();
        service.addListener(consoleListener);
        service.addListener(auditListener);

        TaskApi api = new TaskApi(service);
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

        System.out.println("Interactive mode (" + (mode == ParserFactory.Mode.LLM ? "Live LLM" : "Offline Rule-Based") + ").");
        printCliHelp();

        while (true) {
            System.out.print("\ntask-manager> ");
            String line = reader.readLine();
            if (line == null) {
                break;
            }
            String cmd = line.trim().toLowerCase();
            if (cmd.isEmpty()) {
                continue;
            }
            if ("0".equals(cmd) || "exit".equals(cmd) || "quit".equals(cmd)) {
                System.out.println("Event summary: " + auditListener.getEventCounts());
                break;
            }
            if ("help".equals(cmd) || "?".equals(cmd)) {
                printCliHelp();
                continue;
            }
            handleCliCommand(cmd, reader, api, service, consoleListener, auditListener);
        }
    }

    private static void handleCliCommand(
            String cmd,
            BufferedReader reader,
            TaskApi api,
            TaskService service,
            ConsoleLogListener consoleListener,
            AuditTrailListener auditListener) throws IOException {
        switch (cmd) {
            case "1", "add" -> {
                String title = prompt(reader, "Title: ");
                String desc = prompt(reader, "Description: ");
                String completed = prompt(reader, "Completed (true/false) [false]: ");
                if (completed.isBlank()) completed = "false";
                String dueDate = prompt(reader, "Due date (YYYY-MM-DD, optional): ");
                String priority = prompt(reader, "Priority (LOW/MEDIUM/HIGH) [MEDIUM]: ");
                if (priority.isBlank()) priority = "MEDIUM";
                String idempKey = prompt(reader, "Idempotency key (optional): ");
                System.out.println(api.createTask(
                        new TaskRequest(title, desc, completed, dueDate.isBlank() ? null : dueDate, priority),
                        idempKey.isBlank() ? null : idempKey));
            }
            case "2", "ai" -> {
                String text = prompt(reader, "Describe the task in plain English: ");
                String idempKey = prompt(reader, "Idempotency key (optional): ");
                System.out.println(api.createTaskFromText(text, idempKey.isBlank() ? null : idempKey));
            }
            case "3", "list" -> System.out.println(api.listTasks());
            case "4", "get" -> {
                Integer id = promptInt(reader, "Task ID: ");
                if (id != null) System.out.println(api.getTask(id));
            }
            case "5", "query" -> {
                String completedStr = prompt(reader, "Completed filter (true/false/all) [all]: ");
                String priorityStr = prompt(reader, "Priority filter (LOW/MEDIUM/HIGH/all) [all]: ");
                String search = prompt(reader, "Search keyword (optional): ");
                String dueBeforeStr = prompt(reader, "Due on or before (YYYY-MM-DD, optional): ");
                String sortStr = prompt(reader, "Sort by (id/due/priority/title) [id]: ");
                String pageStr = prompt(reader, "Page [1]: ");
                String sizeStr = prompt(reader, "Page size [10]: ");

                TaskQuery.Builder qb = new TaskQuery.Builder();
                if ("true".equalsIgnoreCase(completedStr) || "false".equalsIgnoreCase(completedStr)) {
                    qb.completed(Boolean.parseBoolean(completedStr));
                }
                if (!priorityStr.isBlank() && !"all".equalsIgnoreCase(priorityStr)) {
                    try {
                        qb.priority(Priority.valueOf(priorityStr.trim().toUpperCase()));
                    } catch (IllegalArgumentException e) {
                        System.out.println("Invalid priority ignored: " + priorityStr);
                    }
                }
                if (!search.isBlank()) qb.search(search);
                if (!dueBeforeStr.isBlank()) {
                    try {
                        qb.dueBefore(DateValidator.parseIsoDate(dueBeforeStr.trim()));
                    } catch (IllegalArgumentException e) {
                        System.out.println("Invalid date ignored: " + e.getMessage());
                    }
                }
                qb.sortBy(resolveSort(sortStr));
                qb.page(parseIntOrDefault(pageStr, 1));
                qb.pageSize(parseIntOrDefault(sizeStr, 10));
                System.out.println(api.queryTasks(qb.build()));
            }
            case "6", "update" -> {
                Integer id = promptInt(reader, "Task ID to update: ");
                if (id == null) return;
                String title = prompt(reader, "New title: ");
                String desc = prompt(reader, "New description: ");
                String completed = prompt(reader, "Completed (true/false): ");
                String dueDate = prompt(reader, "Due date (YYYY-MM-DD, optional): ");
                String priority = prompt(reader, "Priority (LOW/MEDIUM/HIGH): ");
                System.out.println(api.updateTask(
                        id,
                        new TaskRequest(title, desc, completed, dueDate.isBlank() ? null : dueDate, priority)));
            }
            case "7", "complete" -> {
                Integer id = promptInt(reader, "Task ID to complete: ");
                if (id != null) System.out.println(api.completeTask(id));
            }
            case "8", "subtask" -> {
                Integer parentId = promptInt(reader, "Parent task ID: ");
                if (parentId == null) return;
                String title = prompt(reader, "Subtask title: ");
                String desc = prompt(reader, "Subtask description: ");
                String dueDate = prompt(reader, "Due date (YYYY-MM-DD, optional): ");
                String priority = prompt(reader, "Priority (LOW/MEDIUM/HIGH) [MEDIUM]: ");
                if (priority.isBlank()) priority = "MEDIUM";
                System.out.println(api.createSubtask(
                        parentId,
                        new TaskRequest(title, desc, "false", dueDate.isBlank() ? null : dueDate, priority)));
            }
            case "9", "breakdown" -> {
                Integer id = promptInt(reader, "Parent task ID to break down: ");
                if (id == null) return;
                String idempKey = prompt(reader, "Idempotency key (optional): ");
                System.out.println(api.breakDownTask(id, idempKey.isBlank() ? null : idempKey));
            }
            case "10", "delete" -> {
                Integer id = promptInt(reader, "Task ID to delete: ");
                if (id != null) System.out.println(api.deleteTask(id));
            }
            case "11", "events" -> {
                System.out.println("Counts: " + auditListener.getEventCounts());
                String toggle = prompt(reader, "Console logs (on/off/skip) [skip]: ");
                if ("on".equalsIgnoreCase(toggle)) {
                    service.addListener(consoleListener);
                    System.out.println("ConsoleLogListener attached.");
                } else if ("off".equalsIgnoreCase(toggle)) {
                    service.removeListener(consoleListener);
                    System.out.println("ConsoleLogListener detached.");
                }
            }
            case "12", "stats" -> printTaskStats(service);
            default -> System.out.println("Unknown command. Type 'help' to see available commands.");
        }
    }

    private static void printTaskStats(TaskService service) {
        List<Task> all = service.listTasks();
        int completed = 0;
        int subtasks = 0;
        int highPriority = 0;
        for (Task task : all) {
            if (task.isCompleted()) completed++;
            if (task.getParentId() != null) subtasks++;
            if (task.getPriority() == Priority.HIGH) highPriority++;
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", all.size());
        summary.put("completed", completed);
        summary.put("pending", all.size() - completed);
        summary.put("subtasks", subtasks);
        summary.put("highPriority", highPriority);
        System.out.println(SimpleJson.toPrettyJson(summary));
    }

    private static SortStrategy resolveSort(String sortStr) {
        return switch (sortStr.trim().toLowerCase()) {
            case "due" -> new DueDateSortStrategy(true);
            case "priority" -> new PrioritySortStrategy(false);
            case "title" -> new TitleSortStrategy(true);
            default -> new IdSortStrategy(true);
        };
    }

    private static String prompt(BufferedReader reader, String label) throws IOException {
        System.out.print(label);
        String line = reader.readLine();
        return line == null ? "" : line.trim();
    }

    private static Integer promptInt(BufferedReader reader, String label) throws IOException {
        String raw = prompt(reader, label);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            System.out.println("Invalid numeric ID: '" + raw + "'");
            return null;
        }
    }

    private static int parseIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void printCliHelp() {
        System.out.println("""
                Commands:
                  1 / add        Create a validated task
                  2 / ai         Create a task from plain English
                  3 / list       List all tasks
                  4 / get        Get a task by ID
                  5 / query      Filter, search, sort, and paginate tasks
                  6 / update     Update a task
                  7 / complete   Mark a task as completed
                  8 / subtask    Create a subtask under a parent task
                  9 / breakdown  Break a parent task into subtasks
                  10 / delete    Delete a task (cascades to subtasks)
                  11 / events    View audit counts and toggle console listener
                  12 / stats     Show summary task counts
                  0 / exit       Exit interactive CLI""");
    }

    private static void runShowcase() {
        TaskRepository repository = InMemoryTaskRepository.getInstance();
        IdempotencyStore idempotencyStore = IdempotencyStore.getInstance();
        repository.clear();
        idempotencyStore.clear();

        TaskService service = new TaskService(
                repository,
                ParserFactory.createTaskParser(ParserFactory.Mode.RULE_BASED),
                ParserFactory.createBreakdownStrategy(ParserFactory.Mode.RULE_BASED));

        ConsoleLogListener consoleListener = new ConsoleLogListener();
        AuditTrailListener auditListener = new AuditTrailListener();
        service.addListener(consoleListener);
        service.addListener(auditListener);

        TaskApi api = new TaskApi(service);

        printSection("Task Lifecycle (CRUD)");
        System.out.println("createTask:\n" + api.createTask(new TaskRequest(
                "Submit quarterly tax filing",
                "Compile receipts and file quarterly taxes",
                "false",
                "2026-12-20",
                "HIGH")));

        System.out.println("createTask #2:\n" + api.createTask(new TaskRequest(
                "Buy office supplies",
                "Order printer paper, pens, and sticky notes",
                "false",
                "2026-12-10",
                "LOW")));

        System.out.println("getTask(1):\n" + api.getTask(1));
        System.out.println("listTasks():\n" + api.listTasks());

        System.out.println("updateTask(2):\n" + api.updateTask(2, new TaskRequest(
                "Buy office supplies",
                "Order printer paper, pens, folders, and sticky notes",
                "false",
                "2026-12-09",
                "MEDIUM")));

        System.out.println("completeTask(2):\n" + api.completeTask(2));

        printSection("Validation & Error Envelope");
        System.out.println("Invalid TaskRequest (400):\n" + api.createTask(new TaskRequest(
                "   ", "", "yes", "2026-02-30", "URGENT")));
        System.out.println("Unknown Task ID (404):\n" + api.getTask(999));

        printSection("Natural-Language Parsing & API Key Guard");
        TaskApi llmApi = new TaskApi(new TaskService(
                repository,
                ParserFactory.createTaskParser(ParserFactory.Mode.LLM),
                ParserFactory.createBreakdownStrategy(ParserFactory.Mode.LLM)));
        System.out.println("Live LLM parser check:\n"
                + llmApi.createTaskFromText("Remind me to pay rent on the 1st of every month", "demo-llm-check"));

        System.out.println("Offline RuleBasedTaskParser (201):\n" + api.createTaskFromText(
                "Remind me to pay rent on the 1st of every month",
                "rent-key-1"));

        printSection("Subtasks, Breakdown & Cascading Delete");
        System.out.println("Parent task:\n" + api.createTask(new TaskRequest(
                "Launch website",
                "Design mockups, build frontend and deploy to production",
                "false",
                "2026-12-28",
                "HIGH")));

        System.out.println("createSubtask(1):\n" + api.createSubtask(1, new TaskRequest(
                "Export accounting ledger",
                "Download CSV ledger from bank portal",
                "false",
                "2026-12-15",
                "HIGH")));

        System.out.println("breakDownTask(4):\n" + api.breakDownTask(4, "breakdown-key-4"));
        System.out.println("listSubtasks(4):\n" + api.listSubtasks(4));
        System.out.println("Nested subtask rejection (400):\n" + api.createSubtask(5, new TaskRequest(
                "Nested subtask", "Not allowed", "false", null, "LOW")));

        System.out.println("Repository BEFORE deleting parent #4:\n" + api.listTasks());
        System.out.println("deleteTask(4) cascade delete:\n" + api.deleteTask(4));
        System.out.println("Repository AFTER deleting parent #4:\n" + api.listTasks());

        printSection("Idempotent Retries");
        TaskRequest idempReq = new TaskRequest(
                "Renew domain certificate",
                "Renew TLS cert before expiry",
                "false",
                "2026-12-22",
                "HIGH");
        ApiResponse firstTry = api.createTask(idempReq, "cert-key-100");
        ApiResponse retrySame = api.createTask(idempReq, "cert-key-100");
        ApiResponse conflictDiff = api.createTask(new TaskRequest(
                "Different title", "Different payload", "false", null, "LOW"), "cert-key-100");
        System.out.println("First attempt (201):\n" + firstTry);
        System.out.println("Retry with same key & payload (201):\n" + retrySame);
        System.out.println("Retry with same key & different payload (422):\n" + conflictDiff);
        System.out.println("Repository after retry:\n" + api.listTasks());

        printSection("Filtering, Search, Sorting & Pagination");
        TaskQuery query = new TaskQuery.Builder()
                .completed(false)
                .priority(Priority.HIGH)
                .search("tax")
                .dueBefore(LocalDate.of(2026, 12, 31))
                .sortBy(new DueDateSortStrategy(true))
                .page(1)
                .pageSize(5)
                .build();
        System.out.println("Combined queryTasks result:\n" + api.queryTasks(query));

        printSection("Lifecycle Event Observers");
        System.out.println("AuditTrailListener counts: " + auditListener.getEventCounts());
        service.removeListener(consoleListener);
        api.createTask(new TaskRequest(
                "Background cleanup",
                "Detached ConsoleLogListener will not log this event",
                "false",
                null,
                "LOW"));
        System.out.println("AuditTrailListener counts after detaching console listener: "
                + auditListener.getEventCounts());
    }

    private static void printSection(String title) {
        System.out.println("\n--- " + title + " ---");
    }
}
