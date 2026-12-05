package app;

import api.ApiResponse;
import api.TaskApi;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import event.AuditTrailListener;
import event.TaskEventListener;
import model.Priority;
import model.SortStrategy;
import model.Task;
import model.TaskFilter;
import model.TaskQuery;
import model.TaskRequest;
import parser.FakeLlmClient;
import parser.FaultyLlmClient;
import parser.HttpLlmClient;
import parser.LlmClient;
import parser.ParserFactory;
import repository.IdempotencyStore;
import repository.InMemoryTaskRepository;
import repository.TaskRepository;
import service.DueDateSortStrategy;
import service.IdSortStrategy;
import service.PrioritySortStrategy;
import service.TaskService;
import service.TitleSortStrategy;
import util.SimpleJson;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Self-contained test runner verifying CRUD, validation, calendar dates, parser fakes/faults,
 * local HTTP client integration, subtasks, idempotency, concurrency, queries, and events.
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("Running Task Manager test suite...");
        System.out.println();

        testTaskBuilderAndImmutability();
        testCrudLifecycle();
        testValidationRulesAndMultiErrorCollection();
        testStrictCalendarAndLeapYearDates();
        testUnknownIdsReturn404();
        testMissingApiKeyReturns503();
        testRuleBasedTaskParserOffline();
        testFakeLlmTaskParserViaFactory();
        testFaultyLlmTaskParserReturns502AndSavesNothing();
        testBlankTextToCreateFromTextReturns400();
        testSubtasksAndSubtaskOfSubtaskRejected();
        testRuleBasedBreakdown();
        testFakeLlmBreakdownViaFactory();
        testFaultyLlmBreakdownIsAtomicAndReturns502();
        testCascadeDeleteRemovesSubtasks();
        testIdempotentCreateTask();
        testIdempotentCreateFromTextNeverCallsFakeTwice();
        testIdempotentBreakdownNeverCallsFakeTwice();
        testFailedRequestDoesNotConsumeIdempotencyKey();
        testCombinedFilterSearchSortPagination();
        testOpenClosedCustomFilterAndSort();
        testPaginationBeyondLastPageAndInvalidPagination();
        testAllBuiltInFiltersAndSortStrategies();
        testUnexpectedExceptionReturns500ErrorShape();
        testObserverAddAndRemoveListeners();
        testRealHttpLlmClientOverLocalTcpForOpenAiAnthropicGemini();
        testRealHttpLlmClientHandlesHttpErrorAndConnectionRefused();
        testConcurrentIdempotentRetriesAreThreadSafe();

        System.out.println();
        System.out.println("------------------------------------------------------------");
        System.out.println("Summary: " + passed + " passed, " + failed + " failed (total " + (passed + failed) + ")");
        System.out.println("------------------------------------------------------------");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static TaskService newCleanOfflineService() {
        TaskRepository repo = InMemoryTaskRepository.getInstance();
        repo.clear();
        IdempotencyStore.getInstance().clear();
        return new TaskService(
                repo,
                ParserFactory.createRuleBasedTaskParser(),
                ParserFactory.createRuleBasedBreakdownStrategy(),
                IdempotencyStore.getInstance(),
                () -> LocalDate.of(2026, 12, 4));
    }

    private static TaskApi newApiWithFakeLlm(FakeLlmClient fakeClient) {
        TaskRepository repo = InMemoryTaskRepository.getInstance();
        repo.clear();
        IdempotencyStore.getInstance().clear();
        TaskService service = new TaskService(
                repo,
                ParserFactory.createTaskParser(fakeClient),
                ParserFactory.createBreakdownStrategy(fakeClient),
                IdempotencyStore.getInstance(),
                () -> LocalDate.of(2026, 12, 4));
        return new TaskApi(service);
    }

    private static TaskApi newApiWithFaultyLlm(FaultyLlmClient faultyClient) {
        TaskRepository repo = InMemoryTaskRepository.getInstance();
        repo.clear();
        IdempotencyStore.getInstance().clear();
        TaskService service = new TaskService(
                repo,
                ParserFactory.createTaskParser(faultyClient),
                ParserFactory.createBreakdownStrategy(faultyClient),
                IdempotencyStore.getInstance(),
                () -> LocalDate.of(2026, 12, 4));
        return new TaskApi(service);
    }

    private static void testTaskBuilderAndImmutability() {
        runCase("Task Builder sets required fields and optional defaults", () -> {
            Task task = new Task.Builder("Write report", "Draft Q4 summary", false)
                    .priority(Priority.HIGH)
                    .dueDate(LocalDate.of(2026, 12, 15))
                    .build();
            assertEquals("Write report", task.getTitle());
            assertEquals("Draft Q4 summary", task.getDescription());
            assertTrue(!task.isCompleted(), "completed should be false");
            assertEquals(Priority.HIGH, task.getPriority());
            assertEquals(LocalDate.of(2026, 12, 15), task.getDueDate());
            assertTrue(task.getParentId() == null, "parentId should default to null");
        });
    }

    private static void testCrudLifecycle() {
        runCase("CRUD lifecycle: create (201), get (200), list (200), update (200), complete (200), delete (200)", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            ApiResponse createRes = api.createTask(new TaskRequest(
                    "Review PR", "Review authentication module", "false", "2026-12-12", "HIGH"));
            assertEquals(201, createRes.getStatusCode());
            Map<String, Object> created = SimpleJson.parseObject(createRes.getBody());
            int id = ((Number) created.get("id")).intValue();
            assertEquals("Review PR", created.get("title"));

            ApiResponse getRes = api.getTask(id);
            assertEquals(200, getRes.getStatusCode());

            ApiResponse listRes = api.listTasks();
            assertEquals(200, listRes.getStatusCode());
            assertEquals(1L, SimpleJson.parseObject(listRes.getBody()).get("count"));

            ApiResponse updateRes = api.updateTask(id, new TaskRequest(
                    "Review PR #42", "Updated description", "false", "2026-12-13", "MEDIUM"));
            assertEquals(200, updateRes.getStatusCode());
            assertEquals("Review PR #42", SimpleJson.parseObject(updateRes.getBody()).get("title"));

            ApiResponse completeRes = api.completeTask(id);
            assertEquals(200, completeRes.getStatusCode());
            assertEquals(Boolean.TRUE, SimpleJson.parseObject(completeRes.getBody()).get("completed"));

            ApiResponse deleteRes = api.deleteTask(id);
            assertEquals(200, deleteRes.getStatusCode());
            assertEquals(404, api.getTask(id).getStatusCode());
        });
    }

    private static void testValidationRulesAndMultiErrorCollection() {
        runCase("Validation reports all field issues in one 400 response", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            ApiResponse res = api.createTask(new TaskRequest("  ", "", "TRUE", "not-a-date", "CRITICAL"));
            assertEquals(400, res.getStatusCode());
            assertErrorShape(res, "VALIDATION_ERROR");

            Map<String, Object> error = getErrorObject(res);
            @SuppressWarnings("unchecked")
            List<Object> details = (List<Object>) error.get("details");
            assertEquals(5, details.size());

            ApiResponse nullReq = api.createTask(null);
            assertEquals(400, nullReq.getStatusCode());
            assertErrorShape(nullReq, "VALIDATION_ERROR");

            ApiResponse nullFields = api.createTask(new TaskRequest(null, null, null, null, null));
            assertEquals(400, nullFields.getStatusCode());
            assertErrorShape(nullFields, "VALIDATION_ERROR");
        });
    }

    private static void testStrictCalendarAndLeapYearDates() {
        runCase("Calendar validation rejects 2026-02-30, 2025-02-29, 1900-02-29 and accepts leap dates", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            for (String badDate : List.of("2026-02-30", "2025-02-29", "1900-02-29", "2026-04-31", "2026-13-01", "2026-2-5")) {
                ApiResponse bad = api.createTask(new TaskRequest("A", "B", "false", badDate, "LOW"));
                assertEquals(400, bad.getStatusCode());
                assertErrorShape(bad, "VALIDATION_ERROR");
            }

            ApiResponse leap2024 = api.createTask(new TaskRequest("Leap 2024", "Valid leap day", "false", "2024-02-29", "LOW"));
            assertEquals(201, leap2024.getStatusCode());

            ApiResponse leap2000 = api.createTask(new TaskRequest("Leap 2000", "Valid century leap day", "false", "2000-02-29", "LOW"));
            assertEquals(201, leap2000.getStatusCode());

            ApiResponse omittedDate = api.createTask(new TaskRequest("No date", "Optional date", "false", null, "MEDIUM"));
            assertEquals(201, omittedDate.getStatusCode());
        });
    }

    private static void testUnknownIdsReturn404() {
        runCase("Unknown task IDs return 404 NOT_FOUND across all operations", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            for (ApiResponse res : List.of(
                    api.getTask(999),
                    api.updateTask(999, new TaskRequest("T", "D", "false", null, "LOW")),
                    api.completeTask(999),
                    api.deleteTask(999),
                    api.createSubtask(999, new TaskRequest("S", "D", "false", null, "LOW")),
                    api.listSubtasks(999),
                    api.breakDownTask(999, null))) {
                assertEquals(404, res.getStatusCode());
                assertErrorShape(res, "NOT_FOUND");
            }
        });
    }

    private static void testMissingApiKeyReturns503() {
        runCase("Missing LLM_API_KEY returns 503 SERVICE_UNAVAILABLE without crashing", () -> {
            TaskRepository repo = InMemoryTaskRepository.getInstance();
            repo.clear();
            IdempotencyStore.getInstance().clear();
            TaskService service = new TaskService(
                    repo,
                    ParserFactory.createTaskParser(new HttpLlmClient("")),
                    ParserFactory.createBreakdownStrategy(new HttpLlmClient("")));
            TaskApi api = new TaskApi(service);

            ApiResponse res = api.createTaskFromText("Pay rent tomorrow", null);
            assertEquals(503, res.getStatusCode());
            assertErrorShape(res, "SERVICE_UNAVAILABLE");

            api.createTask(new TaskRequest("Parent", "Needs AI breakdown", "false", null, "MEDIUM"));
            ApiResponse bdRes = api.breakDownTask(1, null);
            assertEquals(503, bdRes.getStatusCode());
            assertErrorShape(bdRes, "SERVICE_UNAVAILABLE");
        });
    }

    private static void testRuleBasedTaskParserOffline() {
        runCase("RuleBasedTaskParser handles 'tomorrow', '1st', 'every month', and 'next Friday'", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            ApiResponse rentRes = api.createTaskFromText("Remind me to pay rent on the 1st of every month");
            assertEquals(201, rentRes.getStatusCode());
            Map<String, Object> rent = SimpleJson.parseObject(rentRes.getBody());
            assertEquals("Pay rent", rent.get("title"));
            assertEquals("2027-01-01", rent.get("dueDate"));
            assertEquals("MONTHLY", rent.get("recurrence"));

            ApiResponse tomorrowRes = api.createTaskFromText("Call the dentist tomorrow");
            assertEquals(201, tomorrowRes.getStatusCode());
            Map<String, Object> tomorrow = SimpleJson.parseObject(tomorrowRes.getBody());
            assertEquals("2026-12-05", tomorrow.get("dueDate"));

            ApiResponse fridayRes = api.createTaskFromText("Send invoice next Friday");
            assertEquals(201, fridayRes.getStatusCode());
            Map<String, Object> friday = SimpleJson.parseObject(fridayRes.getBody());
            assertEquals("2026-12-11", friday.get("dueDate"));
        });
    }

    private static void testFakeLlmTaskParserViaFactory() {
        runCase("LLM task parser creates task when stubbed client returns valid JSON", () -> {
            FakeLlmClient fake = new FakeLlmClient(
                    "```json\n{\"title\":\"Renew passport\",\"description\":\"Submit renewal at post office\",\"dueDate\":\"2026-12-11\",\"recurrence\":null}\n```");
            TaskApi api = newApiWithFakeLlm(fake);

            ApiResponse res = api.createTaskFromText("Renew passport next Friday");
            assertEquals(201, res.getStatusCode());
            assertEquals(1, fake.getCallCount());
            assertTrue(fake.getLastPrompt().contains("2026-12-04"), "Prompt should include today's date");

            Map<String, Object> task = SimpleJson.parseObject(res.getBody());
            assertEquals("Renew passport", task.get("title"));
            assertEquals("2026-12-11", task.get("dueDate"));
        });
    }

    private static void testFaultyLlmTaskParserReturns502AndSavesNothing() {
        runCase("Faulty parser responses (empty title, bad date, wrong type, invalid JSON, throw) return 502 and save nothing", () -> {
            for (FaultyLlmClient.FailureMode mode : List.of(
                    FaultyLlmClient.FailureMode.EMPTY_TITLE,
                    FaultyLlmClient.FailureMode.EMPTY_DESCRIPTION,
                    FaultyLlmClient.FailureMode.IMPOSSIBLE_DATE,
                    FaultyLlmClient.FailureMode.WRONG_TYPE,
                    FaultyLlmClient.FailureMode.MALFORMED_JSON,
                    FaultyLlmClient.FailureMode.THROWS_EXCEPTION)) {
                TaskApi api = newApiWithFaultyLlm(new FaultyLlmClient(mode));
                ApiResponse res = api.createTaskFromText("Do something important", null);
                assertEquals(502, res.getStatusCode());
                assertErrorShape(res, "BAD_GATEWAY");
                assertEquals(0, InMemoryTaskRepository.getInstance().findAll().size());
            }
        });
    }

    private static void testBlankTextToCreateFromTextReturns400() {
        runCase("Blank input to createTaskFromText returns 400 VALIDATION_ERROR", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            ApiResponse res = api.createTaskFromText("   ", null);
            assertEquals(400, res.getStatusCode());
            assertErrorShape(res, "VALIDATION_ERROR");
        });
    }

    private static void testSubtasksAndSubtaskOfSubtaskRejected() {
        runCase("Subtasks can be created/listed, while nested subtasks are rejected with 400", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Parent", "Top-level task", "false", null, "HIGH"));

            ApiResponse subRes = api.createSubtask(1, new TaskRequest("Child", "Subtask", "false", null, "MEDIUM"));
            assertEquals(201, subRes.getStatusCode());
            int childId = ((Number) SimpleJson.parseObject(subRes.getBody()).get("id")).intValue();
            assertEquals(1L, SimpleJson.parseObject(subRes.getBody()).get("parentId"));

            ApiResponse listSub = api.listSubtasks(1);
            assertEquals(200, listSub.getStatusCode());
            assertEquals(1L, SimpleJson.parseObject(listSub.getBody()).get("count"));

            ApiResponse nestedSub = api.createSubtask(childId, new TaskRequest("Grandchild", "Not allowed", "false", null, "LOW"));
            assertEquals(400, nestedSub.getStatusCode());
            assertErrorShape(nestedSub, "VALIDATION_ERROR");

            ApiResponse nestedBreakdown = api.breakDownTask(childId);
            assertEquals(400, nestedBreakdown.getStatusCode());
            assertErrorShape(nestedBreakdown, "VALIDATION_ERROR");
        });
    }

    private static void testRuleBasedBreakdown() {
        runCase("RuleBasedBreakdownStrategy splits parent description on commas and 'and'", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest(
                    "Prepare dinner",
                    "Chop vegetables, boil pasta and simmer sauce",
                    "false",
                    "2026-12-08",
                    "MEDIUM"));

            ApiResponse res = api.breakDownTask(1);
            assertEquals(201, res.getStatusCode());
            assertEquals(3L, SimpleJson.parseObject(res.getBody()).get("count"));
        });
    }

    private static void testFakeLlmBreakdownViaFactory() {
        runCase("LlmBreakdownStrategy parses pipe-delimited subtask lines via ParserFactory", () -> {
            FakeLlmClient fake = new FakeLlmClient(
                    "```\nDraft outline|Write key section headings\nWrite examples|Add runnable code snippets\n```");
            TaskApi api = newApiWithFakeLlm(fake);
            api.createTask(new TaskRequest("Write guide", "Create documentation", "false", "2026-12-18", "HIGH"));

            ApiResponse res = api.breakDownTask(1);
            assertEquals(201, res.getStatusCode());
            assertEquals(2L, SimpleJson.parseObject(res.getBody()).get("count"));
            assertEquals(1, fake.getCallCount());
        });
    }

    private static void testFaultyLlmBreakdownIsAtomicAndReturns502() {
        runCase("Atomic breakdown rollback: partial bad line, malformed lines, or errors save zero subtasks", () -> {
            for (FaultyLlmClient.FailureMode mode : List.of(
                    FaultyLlmClient.FailureMode.PARTIAL_INVALID_BREAKDOWN,
                    FaultyLlmClient.FailureMode.MALFORMED_BREAKDOWN,
                    FaultyLlmClient.FailureMode.THROWS_EXCEPTION)) {
                TaskApi api = newApiWithFaultyLlm(new FaultyLlmClient(mode));
                api.createTask(new TaskRequest("Parent", "Needs breakdown", "false", null, "MEDIUM"));

                ApiResponse res = api.breakDownTask(1);
                assertEquals(502, res.getStatusCode());
                assertErrorShape(res, "BAD_GATEWAY");
                assertEquals(0L, SimpleJson.parseObject(api.listSubtasks(1).getBody()).get("count"));
                assertEquals(1, InMemoryTaskRepository.getInstance().findAll().size());
            }
        });
    }

    private static void testCascadeDeleteRemovesSubtasks() {
        runCase("Deleting a parent task removes all of its subtasks", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Parent", "Task 1 and Task 2", "false", null, "MEDIUM"));
            api.breakDownTask(1);
            assertEquals(3, InMemoryTaskRepository.getInstance().findAll().size());

            ApiResponse delRes = api.deleteTask(1);
            assertEquals(200, delRes.getStatusCode());
            assertEquals(3L, SimpleJson.parseObject(delRes.getBody()).get("totalDeleted"));
            assertEquals(0, InMemoryTaskRepository.getInstance().findAll().size());
        });
    }

    private static void testIdempotentCreateTask() {
        runCase("Idempotent createTask replays identical retries and rejects payload changes with 422", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            TaskRequest req = new TaskRequest("Deploy service", "Push v1.0", "false", "2026-12-20", "HIGH");

            ApiResponse r1 = api.createTask(req, "deploy-key-1");
            ApiResponse r2 = api.createTask(req, "deploy-key-1");
            assertEquals(201, r1.getStatusCode());
            assertEquals(201, r2.getStatusCode());
            assertEquals(
                    SimpleJson.parseObject(r1.getBody()).get("id"),
                    SimpleJson.parseObject(r2.getBody()).get("id"));
            assertEquals(1, InMemoryTaskRepository.getInstance().findAll().size());

            TaskRequest diff = new TaskRequest("Deploy other", "Push v2.0", "false", "2026-12-20", "HIGH");
            ApiResponse conflict = api.createTask(diff, "deploy-key-1");
            assertEquals(422, conflict.getStatusCode());
            assertErrorShape(conflict, "CONFLICT");
        });
    }

    private static void testIdempotentCreateFromTextNeverCallsFakeTwice() {
        runCase("Idempotent createTaskFromText skips duplicate parser invocations and detects conflicts", () -> {
            FakeLlmClient fake = new FakeLlmClient(
                    "{\"title\":\"Pay rent\",\"description\":\"Pay apartment rent\",\"dueDate\":\"2027-01-01\",\"recurrence\":\"MONTHLY\"}");
            TaskApi api = newApiWithFakeLlm(fake);

            ApiResponse first = api.createTaskFromText("Remind me to pay rent on the 1st of every month", "nl-key-1");
            ApiResponse second = api.createTaskFromText("Remind me to pay rent on the 1st of every month", "nl-key-1");
            assertEquals(201, first.getStatusCode());
            assertEquals(201, second.getStatusCode());
            assertEquals(1, fake.getCallCount());
            assertEquals(1, InMemoryTaskRepository.getInstance().findAll().size());

            ApiResponse conflict = api.createTaskFromText("Buy groceries tomorrow", "nl-key-1");
            assertEquals(422, conflict.getStatusCode());
            assertErrorShape(conflict, "CONFLICT");
            assertEquals(1, fake.getCallCount());
        });
    }

    private static void testIdempotentBreakdownNeverCallsFakeTwice() {
        runCase("Idempotent breakDownTask skips duplicate LLM calls and rejects different task IDs", () -> {
            FakeLlmClient fake = new FakeLlmClient("Sub A|Desc A\nSub B|Desc B");
            TaskApi api = newApiWithFakeLlm(fake);
            api.createTask(new TaskRequest("Task 1", "First parent", "false", null, "MEDIUM"));
            api.createTask(new TaskRequest("Task 2", "Second parent", "false", null, "MEDIUM"));

            ApiResponse b1 = api.breakDownTask(1, "bd-key-1");
            ApiResponse b2 = api.breakDownTask(1, "bd-key-1");
            assertEquals(201, b1.getStatusCode());
            assertEquals(201, b2.getStatusCode());
            assertEquals(1, fake.getCallCount());
            assertEquals(2L, SimpleJson.parseObject(api.listSubtasks(1).getBody()).get("count"));

            ApiResponse conflict = api.breakDownTask(2, "bd-key-1");
            assertEquals(422, conflict.getStatusCode());
            assertErrorShape(conflict, "CONFLICT");
        });
    }

    private static void testFailedRequestDoesNotConsumeIdempotencyKey() {
        runCase("Failed validation does not store idempotency key so corrected retries succeed", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());

            ApiResponse bad = api.createTask(new TaskRequest("", "Missing title", "false", null, "LOW"), "fixable-key");
            assertEquals(400, bad.getStatusCode());

            ApiResponse fixed = api.createTask(new TaskRequest("Valid title", "Now fixed", "false", null, "LOW"), "fixable-key");
            assertEquals(201, fixed.getStatusCode());
        });
    }

    private static void testCombinedFilterSearchSortPagination() {
        runCase("Filtering, search, sorting, and pagination compose in a single queryTasks call", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Alpha tax", "Prepare tax docs", "false", "2026-12-20", "HIGH"));
            api.createTask(new TaskRequest("Beta tax", "File tax forms", "false", "2026-12-10", "HIGH"));
            api.createTask(new TaskRequest("Gamma tax", "Archive tax receipt", "false", "2026-12-15", "HIGH"));
            api.createTask(new TaskRequest("Done tax", "Already paid tax", "true", "2026-12-05", "HIGH"));
            api.createTask(new TaskRequest("Low tax", "Minor tax note", "false", "2026-12-06", "LOW"));

            TaskQuery query = new TaskQuery.Builder()
                    .completed(false)
                    .priority(Priority.HIGH)
                    .search("tax")
                    .dueBefore(LocalDate.of(2026, 12, 31))
                    .sortBy(new DueDateSortStrategy(true))
                    .page(1)
                    .pageSize(2)
                    .build();

            ApiResponse res = api.queryTasks(query);
            assertEquals(200, res.getStatusCode());
            Map<String, Object> body = SimpleJson.parseObject(res.getBody());
            assertEquals(3L, body.get("totalItems"));
            assertEquals(2L, body.get("totalPages"));
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) body.get("items");
            assertEquals(2, items.size());
            assertEquals("Beta tax", items.get(0).get("title"));
            assertEquals("Gamma tax", items.get(1).get("title"));

            api.createTask(new TaskRequest("Undated task", "No due date", "false", null, "LOW"));
            ApiResponse sortedWithNull = api.queryTasks(new TaskQuery.Builder()
                    .sortBy(new DueDateSortStrategy(true))
                    .build());
            assertEquals(200, sortedWithNull.getStatusCode());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> allSorted = (List<Map<String, Object>>) SimpleJson.parseObject(sortedWithNull.getBody()).get("items");
            assertEquals("Undated task", allSorted.get(allSorted.size() - 1).get("title"));
        });
    }

    private static void testOpenClosedCustomFilterAndSort() {
        runCase("Custom TaskFilter and SortStrategy plug into TaskQuery without modifying TaskService", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Short", "Desc", "false", null, "LOW", "MONTHLY"));
            api.createTask(new TaskRequest("Much longer title", "Desc", "false", null, "LOW", null));

            TaskFilter recurringOnly = task -> task.getRecurrence() != null;
            SortStrategy byTitleLengthDesc = () -> Comparator.comparingInt((Task t) -> t.getTitle().length()).reversed();

            ApiResponse res = api.queryTasks(new TaskQuery.Builder()
                    .addFilter(recurringOnly)
                    .sortBy(byTitleLengthDesc)
                    .build());
            assertEquals(200, res.getStatusCode());
            Map<String, Object> body = SimpleJson.parseObject(res.getBody());
            assertEquals(1L, body.get("totalItems"));
        });
    }

    private static void testPaginationBeyondLastPageAndInvalidPagination() {
        runCase("Page beyond totalPages returns empty items (200); page < 1 returns 400", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Only task", "Desc", "false", null, "MEDIUM"));

            ApiResponse beyond = api.queryTasks(new TaskQuery.Builder().page(5).pageSize(10).build());
            assertEquals(200, beyond.getStatusCode());
            Map<String, Object> body = SimpleJson.parseObject(beyond.getBody());
            @SuppressWarnings("unchecked")
            List<Object> items = (List<Object>) body.get("items");
            assertEquals(0, items.size());
            assertEquals(1L, body.get("totalItems"));
            assertEquals(1L, body.get("totalPages"));

            ApiResponse badPage = api.queryTasks(new TaskQuery.Builder().page(0).pageSize(0).build());
            assertEquals(400, badPage.getStatusCode());
            assertErrorShape(badPage, "VALIDATION_ERROR");
        });
    }

    private static void testAllBuiltInFiltersAndSortStrategies() {
        runCase("Built-in filters (topLevelOnly, parentId, dueAfter) and sorters (Priority, Title, Id) work", () -> {
            TaskApi api = new TaskApi(newCleanOfflineService());
            api.createTask(new TaskRequest("Zebra", "First", "false", "2026-12-10", "LOW"));
            api.createTask(new TaskRequest("Alpha", "Second", "false", "2026-12-20", "HIGH"));
            api.createSubtask(1, new TaskRequest("Child", "Subtask", "false", "2026-12-12", "MEDIUM"));

            ApiResponse byPriority = api.queryTasks(new TaskQuery.Builder()
                    .topLevelOnly(true)
                    .sortBy(new PrioritySortStrategy(false))
                    .build());
            assertEquals(200, byPriority.getStatusCode());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> priItems = (List<Map<String, Object>>) SimpleJson.parseObject(byPriority.getBody()).get("items");
            assertEquals(2, priItems.size());
            assertEquals("Alpha", priItems.get(0).get("title"));

            ApiResponse byTitle = api.queryTasks(new TaskQuery.Builder()
                    .sortBy(new TitleSortStrategy(true))
                    .build());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> titleItems = (List<Map<String, Object>>) SimpleJson.parseObject(byTitle.getBody()).get("items");
            assertEquals("Alpha", titleItems.get(0).get("title"));
            assertEquals("Zebra", titleItems.get(2).get("title"));

            ApiResponse byParent = api.queryTasks(new TaskQuery.Builder()
                    .parentId(1)
                    .dueAfter(LocalDate.of(2026, 12, 11))
                    .sortBy(new IdSortStrategy(false))
                    .build());
            assertEquals(1L, SimpleJson.parseObject(byParent.getBody()).get("totalItems"));
        });
    }

    private static void testUnexpectedExceptionReturns500ErrorShape() {
        runCase("Unexpected runtime exceptions return 500 INTERNAL_ERROR in standard error shape", () -> {
            TaskService brokenService = new TaskService(InMemoryTaskRepository.getInstance()) {
                @Override
                public Task getTask(int id) {
                    throw new IllegalStateException("Simulated unexpected storage failure");
                }
            };
            TaskApi api = new TaskApi(brokenService);
            ApiResponse res = api.getTask(1);
            assertEquals(500, res.getStatusCode());
            assertErrorShape(res, "INTERNAL_ERROR");
        });
    }

    private static void testObserverAddAndRemoveListeners() {
        runCase("Event listeners receive CREATED, UPDATED, COMPLETED, DELETED and stop on removal", () -> {
            TaskService service = newCleanOfflineService();
            AuditTrailListener audit = new AuditTrailListener();
            final int[] tempCount = {0};
            TaskEventListener tempListener = (type, task) -> tempCount[0]++;

            service.addListener(audit);
            service.addListener(tempListener);
            TaskApi api = new TaskApi(service);

            api.createTask(new TaskRequest("Task A", "Desc", "false", null, "MEDIUM"));
            api.updateTask(1, new TaskRequest("Task A+", "Desc+", "false", null, "HIGH"));
            api.completeTask(1);
            api.completeTask(1); // Idempotent completion does not emit duplicate event
            assertEquals(3, tempCount[0]);

            service.removeListener(tempListener);
            api.deleteTask(1);
            assertEquals(3, tempCount[0]);
            assertEquals(1, audit.getCount(TaskEventListener.EVENT_CREATED));
            assertEquals(1, audit.getCount(TaskEventListener.EVENT_UPDATED));
            assertEquals(1, audit.getCount(TaskEventListener.EVENT_COMPLETED));
            assertEquals(1, audit.getCount(TaskEventListener.EVENT_DELETED));
        });
    }

    private static void testRealHttpLlmClientOverLocalTcpForOpenAiAnthropicGemini() {
        runCase("HttpLlmClient over live TCP/HTTP supports OpenAI, Anthropic, and Gemini wire protocols", () -> {
            HttpServer server = null;
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                int port = server.getAddress().getPort();

                server.createContext("/openai", exchange -> {
                    String auth = exchange.getRequestHeaders().getFirst("Authorization");
                    String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    Map<String, Object> parsedReq = SimpleJson.parseObject(reqBody);
                    if (!"Bearer sk-test-openai".equals(auth) || !parsedReq.containsKey("messages")) {
                        sendHttp(exchange, 401, "{\"error\":\"unauthorized\"}");
                        return;
                    }
                    String assistantJson = "{\"title\":\"Pay electricity bill\",\"description\":\"Pay utility bill by 2026-12-15\",\"dueDate\":\"2026-12-15\",\"recurrence\":\"MONTHLY\"}";
                    String openAiPayload = SimpleJson.toJson(Map.of(
                            "choices", List.of(Map.of("message", Map.of("content", assistantJson)))));
                    sendHttp(exchange, 200, openAiPayload);
                });

                server.createContext("/anthropic", exchange -> {
                    String key = exchange.getRequestHeaders().getFirst("x-api-key");
                    String version = exchange.getRequestHeaders().getFirst("anthropic-version");
                    if (!"sk-ant-test".equals(key) || !"2023-06-01".equals(version)) {
                        sendHttp(exchange, 401, "{\"error\":\"unauthorized\"}");
                        return;
                    }
                    String breakdownText = "Gather receipts|Collect Q4 utility invoices\nSubmit payment|Pay bill online before cutoff";
                    String anthropicPayload = SimpleJson.toJson(Map.of(
                            "content", List.of(Map.of("type", "text", "text", breakdownText))));
                    sendHttp(exchange, 200, anthropicPayload);
                });

                server.createContext("/gemini", exchange -> {
                    String key = exchange.getRequestHeaders().getFirst("x-goog-api-key");
                    if (!"AIzaTestKey".equals(key)) {
                        sendHttp(exchange, 403, "{\"error\":\"forbidden\"}");
                        return;
                    }
                    String assistantJson = "{\"title\":\"Book flight\",\"description\":\"Book return ticket\",\"dueDate\":\"2026-12-22\",\"recurrence\":null}";
                    String geminiPayload = SimpleJson.toJson(Map.of(
                            "candidates", List.of(Map.of("content", Map.of("parts", List.of(Map.of("text", assistantJson)))))));
                    sendHttp(exchange, 200, geminiPayload);
                });

                server.start();

                TaskRepository repo = InMemoryTaskRepository.getInstance();
                repo.clear();
                IdempotencyStore.getInstance().clear();

                HttpLlmClient openAiClient = new HttpLlmClient(
                        "sk-test-openai", "openai", "gpt-4o-mini", "http://127.0.0.1:" + port + "/openai");
                HttpLlmClient anthropicClient = new HttpLlmClient(
                        "sk-ant-test", "anthropic", "claude-3-5-haiku-latest", "http://127.0.0.1:" + port + "/anthropic");
                TaskApi openAiApi = new TaskApi(new TaskService(
                        repo,
                        ParserFactory.createTaskParser(openAiClient),
                        ParserFactory.createBreakdownStrategy(anthropicClient),
                        IdempotencyStore.getInstance(),
                        () -> LocalDate.of(2026, 12, 4)));

                ApiResponse created = openAiApi.createTaskFromText("Pay electricity bill on the 15th monthly", "http-openai-1");
                assertEquals(201, created.getStatusCode());
                Map<String, Object> createdMap = SimpleJson.parseObject(created.getBody());
                assertEquals("Pay electricity bill", createdMap.get("title"));
                assertEquals("MONTHLY", createdMap.get("recurrence"));

                int parentId = ((Number) createdMap.get("id")).intValue();
                ApiResponse broken = openAiApi.breakDownTask(parentId, "http-anth-1");
                assertEquals(201, broken.getStatusCode());
                assertEquals(2L, SimpleJson.parseObject(broken.getBody()).get("count"));

                HttpLlmClient geminiClient = new HttpLlmClient(
                        "AIzaTestKey", "gemini", "gemini-2.5-flash", "http://127.0.0.1:" + port + "/gemini");
                TaskApi geminiApi = new TaskApi(new TaskService(
                        repo,
                        ParserFactory.createTaskParser(geminiClient),
                        ParserFactory.createBreakdownStrategy(geminiClient),
                        IdempotencyStore.getInstance(),
                        () -> LocalDate.of(2026, 12, 4)));
                ApiResponse gemRes = geminiApi.createTaskFromText("Book flight on 2026-12-22", "http-gem-1");
                assertEquals(201, gemRes.getStatusCode());
                assertEquals("Book flight", SimpleJson.parseObject(gemRes.getBody()).get("title"));
            } catch (IOException e) {
                throw new RuntimeException(e);
            } finally {
                if (server != null) {
                    server.stop(0);
                }
            }
        });
    }

    private static void testRealHttpLlmClientHandlesHttpErrorAndConnectionRefused() {
        runCase("HttpLlmClient maps HTTP 500, invalid JSON body, and connection refused to 502", () -> {
            HttpServer server = null;
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                int port = server.getAddress().getPort();
                server.createContext("/err500", exchange -> sendHttp(exchange, 500, "{\"error\":\"internal\"}"));
                server.createContext("/badjson", exchange -> sendHttp(exchange, 200, "not-valid-json"));
                server.start();

                TaskRepository repo = InMemoryTaskRepository.getInstance();
                repo.clear();
                IdempotencyStore.getInstance().clear();

                HttpLlmClient errClient = new HttpLlmClient("sk-test", "openai", null, "http://127.0.0.1:" + port + "/err500");
                TaskApi errApi = new TaskApi(new TaskService(
                        repo, ParserFactory.createTaskParser(errClient), ParserFactory.createRuleBasedBreakdownStrategy()));
                ApiResponse res500 = errApi.createTaskFromText("Test error", null);
                assertEquals(502, res500.getStatusCode());
                assertErrorShape(res500, "BAD_GATEWAY");

                HttpLlmClient badJsonClient = new HttpLlmClient("sk-test", "openai", null, "http://127.0.0.1:" + port + "/badjson");
                TaskApi badJsonApi = new TaskApi(new TaskService(
                        repo, ParserFactory.createTaskParser(badJsonClient), ParserFactory.createRuleBasedBreakdownStrategy()));
                ApiResponse resBadJson = badJsonApi.createTaskFromText("Test bad json", null);
                assertEquals(502, resBadJson.getStatusCode());
                assertErrorShape(resBadJson, "BAD_GATEWAY");

                int closedPort;
                try (ServerSocket tmp = new ServerSocket(0)) {
                    closedPort = tmp.getLocalPort();
                }
                HttpLlmClient downClient = new HttpLlmClient("sk-test", "openai", null, "http://127.0.0.1:" + closedPort + "/down");
                TaskApi downApi = new TaskApi(new TaskService(
                        repo, ParserFactory.createTaskParser(downClient), ParserFactory.createRuleBasedBreakdownStrategy()));
                ApiResponse resDown = downApi.createTaskFromText("Test connection refused", null);
                assertEquals(502, resDown.getStatusCode());
                assertErrorShape(resDown, "BAD_GATEWAY");
                assertEquals(0, repo.findAll().size());
            } catch (IOException e) {
                throw new RuntimeException(e);
            } finally {
                if (server != null) {
                    server.stop(0);
                }
            }
        });
    }

    private static void testConcurrentIdempotentRetriesAreThreadSafe() {
        runCase("8 concurrent threads sharing an idempotencyKey invoke LLM once and persist 1 task", () -> {
            TaskRepository repo = InMemoryTaskRepository.getInstance();
            repo.clear();
            IdempotencyStore.getInstance().clear();

            AtomicInteger atomicCalls = new AtomicInteger(0);
            LlmClient threadSafeLlm = prompt -> {
                atomicCalls.incrementAndGet();
                try {
                    Thread.sleep(30);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "{\"title\":\"Concurrent task\",\"description\":\"Created safely under contention\",\"dueDate\":\"2026-12-30\",\"recurrence\":null}";
            };

            TaskApi api = new TaskApi(new TaskService(
                    repo,
                    ParserFactory.createTaskParser(threadSafeLlm),
                    ParserFactory.createRuleBasedBreakdownStrategy(),
                    IdempotencyStore.getInstance(),
                    () -> LocalDate.of(2026, 12, 4)));

            int threadCount = 8;
            ExecutorService pool = Executors.newFixedThreadPool(threadCount);
            CountDownLatch ready = new CountDownLatch(threadCount);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<ApiResponse>> futures = new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {
                Callable<ApiResponse> task = () -> {
                    ready.countDown();
                    start.await();
                    return api.createTaskFromText("Concurrent task on 2026-12-30", "shared-concurrent-key");
                };
                futures.add(pool.submit(task));
            }

            try {
                ready.await();
                start.countDown();
                Set<Long> returnedIds = new HashSet<>();
                for (Future<ApiResponse> f : futures) {
                    ApiResponse res = f.get();
                    assertEquals(201, res.getStatusCode());
                    returnedIds.add(((Number) SimpleJson.parseObject(res.getBody()).get("id")).longValue());
                }
                assertEquals(1, returnedIds.size());
                assertEquals(1, atomicCalls.get());
                assertEquals(1, repo.findAll().size());
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                pool.shutdownNow();
            }
        });
    }

    private static void sendHttp(HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void assertErrorShape(ApiResponse response, String expectedCode) {
        Map<String, Object> error = getErrorObject(response);
        assertTrue(error.get("code") instanceof String, "error.code must be a String");
        assertTrue(error.get("message") instanceof String, "error.message must be a String");
        assertTrue(error.get("details") instanceof List<?>, "error.details must be an array");
        assertEquals(expectedCode, error.get("code"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getErrorObject(ApiResponse response) {
        Map<String, Object> root = SimpleJson.parseObject(response.getBody());
        assertTrue(root.get("error") instanceof Map<?, ?>, "response body must contain 'error' object");
        return (Map<String, Object>) root.get("error");
    }

    private static void runCase(String name, Runnable body) {
        try {
            body.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + t.getMessage());
        }
    }

    private static void assertEquals(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertEquals(int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError("Expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertEquals(long expected, Object actual) {
        if (!(actual instanceof Number n) || n.longValue() != expected) {
            throw new AssertionError("Expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
