# Task Manager

A pure-Java (JDK 17) task management service that turns plain-English requests into structured tasks, breaks parent tasks into subtasks, validates inputs into a single consistent JSON error format, enforces safe idempotent retries, supports composable filtering/sorting/pagination, and broadcasts lifecycle events.

The service is structured like a REST backend without any web framework or external dependencies: every `TaskApi` operation returns an `ApiResponse` carrying a status code (`200`, `201`, `400`, `404`, `422`, `500`, `502`, `503`) and a JSON body, so the same service layer can later sit behind Spring Boot controllers unchanged.

---

## Project Layout

Production source code lives under `src/`, and automated tests and LLM test doubles live separately under `test/`:

```text
TaskManager/
├── .gitignore
├── .env.example
├── README.md
├── API_CONTRACT.md
├── src/
│   ├── api/
│   │   ├── ApiResponse.java               # Status code + JSON body envelope
│   │   ├── ErrorResponseFactory.java      # Single factory building error JSON responses
│   │   └── TaskApi.java                   # Public operation facade with try/catch boundary
│   ├── app/
│   │   └── Main.java                      # Showcase runner + --interactive terminal CLI
│   ├── event/
│   │   ├── AuditTrailListener.java        # Tracks event counts and audit trail
│   │   ├── ConsoleLogListener.java        # Prints task lifecycle events to stdout
│   │   └── TaskEventListener.java         # Observer interface and event constants
│   ├── exception/
│   │   ├── ApiException.java              # Base exception (statusCode, errorCode, details)
│   │   ├── BadGatewayException.java       # 502 upstream/parser failure
│   │   ├── ConflictException.java         # 422 idempotency key mismatch
│   │   ├── FieldIssue.java                # Immutable {field, issue} detail record
│   │   ├── NotFoundException.java         # 404 unknown task ID
│   │   ├── ServiceUnavailableException.java # 503 missing LLM_API_KEY
│   │   └── ValidationException.java       # 400 collected field validation failures
│   ├── model/
│   │   ├── PagedResult.java               # Paginated query result metadata + items
│   │   ├── Priority.java                  # LOW, MEDIUM, HIGH
│   │   ├── SortStrategy.java              # Open/Closed sort contract
│   │   ├── Task.java                      # Immutable entity created via Task.Builder
│   │   ├── TaskFilter.java                # Open/Closed filter contract
│   │   ├── TaskQuery.java                 # Query specification created via TaskQuery.Builder
│   │   └── TaskRequest.java               # Raw unvalidated String input DTO
│   ├── parser/
│   │   ├── BreakdownStrategy.java         # Strategy interface for subtask generation
│   │   ├── HttpLlmClient.java             # JDK HttpClient adapter (OpenAI/Anthropic/Gemini)
│   │   ├── LlmBreakdownStrategy.java      # Pipe-delimited LLM subtask parser
│   │   ├── LlmClient.java                 # Minimal LLM completion abstraction
│   │   ├── LlmSupport.java                # Shared LLM call & fence-stripping helpers
│   │   ├── LlmTaskParser.java             # JSON-based LLM task parser
│   │   ├── ParsedTask.java                # Unvalidated parser output
│   │   ├── ParserFactory.java             # Selects LLM, rule-based, or injected LlmClient
│   │   ├── RuleBasedBreakdownStrategy.java # Offline clause-splitting breakdown
│   │   ├── RuleBasedTaskParser.java       # Offline date/recurrence parser
│   │   └── TaskParser.java                # Strategy interface for natural-language parsing
│   ├── repository/
│   │   ├── IdempotencyStore.java          # Thread-safe Singleton for retry deduplication
│   │   ├── InMemoryTaskRepository.java    # Thread-safe Singleton in-memory store
│   │   └── TaskRepository.java            # Persistence interface (Dependency Inversion)
│   ├── service/
│   │   ├── CompletedFilter.java           # Filters by completion status
│   │   ├── DeleteResult.java              # Parent + deleted subtask summary
│   │   ├── DueDateFilter.java             # Inclusive due-date range filter
│   │   ├── DueDateSortStrategy.java       # Sorts by dueDate (nulls last)
│   │   ├── IdSortStrategy.java            # Sorts by task ID
│   │   ├── ParentIdFilter.java          # Filters by parentId or top-level tasks
│   │   ├── PriorityFilter.java          # Filters by Priority
│   │   ├── PrioritySortStrategy.java      # Sorts by Priority
│   │   ├── SearchFilter.java              # Case-insensitive keyword search
│   │   ├── TaskService.java               # Business logic and Observer subject
│   │   ├── TaskValidator.java             # Validates TaskRequest and collects all issues
│   │   └── TitleSortStrategy.java         # Alphabetical case-insensitive sort
│   └── util/
│       ├── DateValidator.java             # Strict YYYY-MM-DD & leap-year validation
│       └── SimpleJson.java                # Recursive-descent JSON parser and serializer
└── test/
    ├── app/
    │   └── TestRunner.java                # 28-case test suite (offline + local TCP/HTTP + threads)
    └── parser/
        ├── FakeLlmClient.java             # Deterministic fake LlmClient counting calls
        └── FaultyLlmClient.java           # Fault-injecting client (bad JSON/dates/throws)
```

---

## Setup & Running

### Requirements
- **JDK 17 or newer** (verified on OpenJDK `17.0.10`)
- No third-party JARs or build tools required

### Compile & Run (Windows PowerShell)

```powershell
New-Item -ItemType Directory -Force -Path out, out-test | Out-Null

# 1. Compile production sources
$srcFiles = (Get-ChildItem -Path src -Recurse -Filter *.java).FullName
javac -Xlint:all -Werror -encoding UTF-8 -d out $srcFiles

# 2. Run showcase demo or live interactive CLI
java -cp out app.Main
java -cp out app.Main --interactive

# 3. Compile and run tests
$testFiles = (Get-ChildItem -Path test -Recurse -Filter *.java).FullName
javac -Xlint:all -Werror -encoding UTF-8 -d out-test -cp out $testFiles
java -cp "out;out-test" app.TestRunner
```

### Compile & Run (macOS / Linux)

```bash
mkdir -p out out-test
javac -Xlint:all -Werror -encoding UTF-8 -d out $(find src -name "*.java")

java -cp out app.Main
java -cp out app.Main --interactive

javac -Xlint:all -Werror -encoding UTF-8 -d out-test -cp out $(find test -name "*.java")
java -cp "out:out-test" app.TestRunner
```

### Configuring `LLM_API_KEY` (Optional)

Tests and offline mode work without any API key or network access. To connect `HttpLlmClient` to OpenAI, Anthropic, or Google Gemini, export `LLM_API_KEY` before starting `Main` (never commit `.env` or real keys):

```powershell
# PowerShell
$env:LLM_API_KEY="your-api-key-here"
# Optional: $env:LLM_PROVIDER="openai" | "anthropic" | "gemini"
# Optional: $env:LLM_MODEL="gpt-4o-mini"
java -cp out app.Main --interactive
```

```bash
# Bash / Zsh
export LLM_API_KEY="your-api-key-here"
java -cp out app.Main --interactive
```

If `LLM_API_KEY` is absent when an LLM strategy executes, `TaskApi` catches `ServiceUnavailableException` and returns HTTP `503` (`SERVICE_UNAVAILABLE`) in the standard JSON error shape.

---

## Extending `TaskParser`

Natural-language parsing is abstracted behind `parser.TaskParser`:

```java
package parser;

public interface TaskParser {
    ParsedTask parse(String text, String today);
}
```

Any custom implementation can be injected into `TaskService` via its constructor without touching service or API code:

```java
TaskParser customParser = (text, today) ->
        new ParsedTask("Custom: " + text, text, today, null);

TaskService service = new TaskService(
        InMemoryTaskRepository.getInstance(),
        customParser,
        ParserFactory.createBreakdownStrategy(ParserFactory.Mode.RULE_BASED));
```

Every `ParsedTask` returned by a parser still passes through `TaskValidator.validateAndBuild(...)` before saving; invalid model or parser output fails safely with `502 BAD_GATEWAY`.

---

## `TaskApi` Operations & Sample Responses

See [`API_CONTRACT.md`](API_CONTRACT.md) for full request/response schemas and the error code catalog.

| Operation | Parameters | Success | Error Statuses |
|---|---|---|---|
| `createTask` | `TaskRequest request` [, `String idempotencyKey`] | `201` | `400`, `422`, `500` |
| `getTask` | `int id` | `200` | `404`, `500` |
| `listTasks` | *(none)* | `200` | `500` |
| `queryTasks` | `TaskQuery query` | `200` | `400`, `500` |
| `updateTask` | `int id, TaskRequest request` | `200` | `400`, `404`, `500` |
| `completeTask` | `int id` | `200` | `404`, `500` |
| `deleteTask` | `int id` | `200` | `404`, `500` |
| `createTaskFromText` | `String text` [, `String idempotencyKey`] | `201` | `400`, `422`, `502`, `503`, `500` |
| `createSubtask` | `int parentId, TaskRequest request` | `201` | `400`, `404`, `500` |
| `listSubtasks` | `int parentId` | `200` | `404`, `500` |
| `breakDownTask` | `int id` [, `String idempotencyKey`] | `201` | `400`, `404`, `422`, `502`, `503`, `500` |

### Examples

#### `createTask` (`201`)
```java
api.createTask(new TaskRequest(
        "Submit quarterly tax filing",
        "Compile receipts and file quarterly taxes",
        "false",
        "2026-12-20",
        "HIGH"));
```
```json
{
  "status": 201,
  "body": {
    "id": 1,
    "title": "Submit quarterly tax filing",
    "description": "Compile receipts and file quarterly taxes",
    "completed": false,
    "dueDate": "2026-12-20",
    "priority": "HIGH",
    "recurrence": null,
    "parentId": null,
    "createdAt": "2026-12-04T20:03:16",
    "updatedAt": "2026-12-04T20:03:16"
  }
}
```

#### `getTask` (`200`) & `listTasks` (`200`)
```java
api.getTask(1);
api.listTasks();
```
```json
{
  "status": 200,
  "body": {
    "tasks": [
      {
        "id": 1,
        "title": "Submit quarterly tax filing",
        "description": "Compile receipts and file quarterly taxes",
        "completed": false,
        "dueDate": "2026-12-20",
        "priority": "HIGH",
        "recurrence": null,
        "parentId": null,
        "createdAt": "2026-12-04T20:03:16",
        "updatedAt": "2026-12-04T20:03:16"
      }
    ],
    "count": 1
  }
}
```

#### `updateTask` (`200`) & `completeTask` (`200`)
```java
api.updateTask(2, new TaskRequest(
        "Buy office supplies",
        "Order printer paper, pens, folders, and sticky notes",
        "false",
        "2026-12-09",
        "MEDIUM"));
api.completeTask(2);
```
```json
{
  "status": 200,
  "body": {
    "id": 2,
    "title": "Buy office supplies",
    "description": "Order printer paper, pens, folders, and sticky notes",
    "completed": true,
    "dueDate": "2026-12-09",
    "priority": "MEDIUM",
    "recurrence": null,
    "parentId": null,
    "createdAt": "2026-12-04T20:03:16",
    "updatedAt": "2026-12-04T20:03:16"
  }
}
```

#### Multi-Field Validation Error (`400`)
```java
api.createTask(new TaskRequest("   ", "", "yes", "2026-02-30", "URGENT"));
```
```json
{
  "status": 400,
  "body": {
    "error": {
      "code": "VALIDATION_ERROR",
      "message": "Validation failed",
      "details": [
        { "field": "title", "issue": "must not be empty" },
        { "field": "description", "issue": "must not be empty" },
        { "field": "completed", "issue": "must be exactly 'true' or 'false'" },
        { "field": "dueDate", "issue": "day 30 is invalid for 2026-02" },
        { "field": "priority", "issue": "must be LOW, MEDIUM, or HIGH" }
      ]
    }
  }
}
```

#### `createTaskFromText` (`201` / `503`)
```java
api.createTaskFromText("Remind me to pay rent on the 1st of every month", "rent-key-1");
```
```json
{
  "status": 201,
  "body": {
    "id": 3,
    "title": "Pay rent",
    "description": "Remind me to pay rent on the 1st of every month",
    "completed": false,
    "dueDate": "2027-01-01",
    "priority": "MEDIUM",
    "recurrence": "MONTHLY",
    "parentId": null,
    "createdAt": "2026-12-04T20:03:16",
    "updatedAt": "2026-12-04T20:03:16"
  }
}
```
When `LLM_API_KEY` is missing in live LLM mode:
```json
{
  "status": 503,
  "body": {
    "error": {
      "code": "SERVICE_UNAVAILABLE",
      "message": "LLM_API_KEY environment variable is not set",
      "details": [
        { "field": "LLM_API_KEY", "issue": "missing or blank" }
      ]
    }
  }
}
```

#### `createSubtask` (`201`), `breakDownTask` (`201`), & `listSubtasks` (`200`)
```java
api.createSubtask(1, new TaskRequest(
        "Export accounting ledger",
        "Download CSV ledger from bank portal",
        "false",
        "2026-12-15",
        "HIGH"));
api.breakDownTask(4, "breakdown-key-4");
api.listSubtasks(4);
```
```json
{
  "status": 201,
  "body": {
    "parentId": 4,
    "subtasks": [
      {
        "id": 6,
        "title": "Design mockups",
        "description": "Subtask of 'Launch website': Design mockups",
        "completed": false,
        "dueDate": "2026-12-28",
        "priority": "HIGH",
        "recurrence": null,
        "parentId": 4,
        "createdAt": "2026-12-04T20:03:16",
        "updatedAt": "2026-12-04T20:03:16"
      },
      {
        "id": 7,
        "title": "Build frontend",
        "description": "Subtask of 'Launch website': Build frontend",
        "completed": false,
        "dueDate": "2026-12-28",
        "priority": "HIGH",
        "recurrence": null,
        "parentId": 4,
        "createdAt": "2026-12-04T20:03:16",
        "updatedAt": "2026-12-04T20:03:16"
      },
      {
        "id": 8,
        "title": "Deploy to production",
        "description": "Subtask of 'Launch website': Deploy to production",
        "completed": false,
        "dueDate": "2026-12-28",
        "priority": "HIGH",
        "recurrence": null,
        "parentId": 4,
        "createdAt": "2026-12-04T20:03:16",
        "updatedAt": "2026-12-04T20:03:16"
      }
    ],
    "count": 3
  }
}
```

#### `deleteTask` (`200`)
```java
api.deleteTask(4);
```
```json
{
  "status": 200,
  "body": {
    "deletedId": 4,
    "deletedSubtaskIds": [6, 7, 8],
    "totalDeleted": 4
  }
}
```

#### `queryTasks` (`200`)
```java
TaskQuery query = new TaskQuery.Builder()
        .completed(false)
        .priority(Priority.HIGH)
        .search("tax")
        .dueBefore(LocalDate.of(2026, 12, 31))
        .sortBy(new DueDateSortStrategy(true))
        .page(1)
        .pageSize(5)
        .build();
api.queryTasks(query);
```
```json
{
  "status": 200,
  "body": {
    "items": [
      {
        "id": 1,
        "title": "Submit quarterly tax filing",
        "description": "Compile receipts and file quarterly taxes",
        "completed": false,
        "dueDate": "2026-12-20",
        "priority": "HIGH",
        "recurrence": null,
        "parentId": null,
        "createdAt": "2026-12-04T20:03:16",
        "updatedAt": "2026-12-04T20:03:16"
      }
    ],
    "page": 1,
    "pageSize": 5,
    "totalItems": 1,
    "totalPages": 1
  }
}
```

---

## Design Patterns

- **Builder** (`Task.Builder`, `TaskQuery.Builder`): Enforces required fields (`title`, `description`, `completed`) on immutable `Task` instances and builds optional filter/sort/pagination queries cleanly.
- **Singleton** (`InMemoryTaskRepository`, `IdempotencyStore`): Double-checked locking with synchronized operations and per-key idempotency locks for safe concurrent retries.
- **Factory** (`ParserFactory`, `ErrorResponseFactory`): Isolates parser/strategy instantiation (live HTTP, rule-based, auto, or fake client) and standardizes every error `ApiResponse` in one place.
- **Strategy** (`TaskParser`, `BreakdownStrategy`, `TaskFilter`, `SortStrategy`): Allows swapping parsers, breakdown rules, filters, and sort comparators without modifying `TaskService`.
- **Observer** (`TaskService` subject, `TaskEventListener` -> `ConsoleLogListener`, `AuditTrailListener`): Publishes `CREATED`, `UPDATED`, `COMPLETED`, and `DELETED` events to listeners registered at runtime.

---

## LLM Prompts & Rationale

### Task Extraction (`LlmTaskParser.buildPrompt`)
```text
Today's date is <today> (YYYY-MM-DD).
Extract a single task from the user's request below.
Reply with ONLY a valid JSON object containing exactly these keys:
  "title": concise actionable task title (non-empty string),
  "description": clear description of the task (non-empty string),
  "dueDate": resolved calendar date in YYYY-MM-DD format relative to today, or null,
  "recurrence": recurrence pattern such as "DAILY", "WEEKLY", "MONTHLY", "YEARLY", or null.
Do not include markdown code fences, explanations, or extra text.

User request: <text>
```
Anchoring `<today>` in `YYYY-MM-DD` lets the model resolve relative dates like `"tomorrow"` or `"next Friday"`. Fixing the exact four keys keeps JSON parsing deterministic in `SimpleJson`, while `LlmTaskParser` still enforces string type checks and runs every parsed object through `TaskValidator` so malformed or invalid outputs fail with `502` before saving.

### Task Breakdown (`LlmBreakdownStrategy.buildPrompt`)
```text
Break the following task into 2 to 5 concrete, actionable subtasks.
Reply with ONLY one subtask per line in the exact format:
title|description
Rules:
- Do not add bullet points, numbers, headings, or markdown code blocks.
- Each line must contain exactly one '|' separator.
- Both title and description must be non-empty.

Parent Task Title: <title>
Parent Task Description: <description>
Parent Due Date: <due>
Parent Priority: <priority>
```
A line-oriented `title|description` format avoids brittle nested JSON array generation, lets `LlmBreakdownStrategy` catch malformed lines immediately, and pairs with atomic pre-validation in `TaskService.breakDownTask` so zero subtasks are saved if any single line fails validation.

---

## Test Critique & Hardening Notes

The initial test checklist focused on happy-path CRUD, single-field null checks, and basic keyword parsing. Reviewing edge cases surfaced several gaps that are now covered in [TestRunner.java](test/app/TestRunner.java):

1. **Multi-error aggregation & strict booleans**: Added simultaneous 5-field failure checks, `null` `TaskRequest` / `null` fields checks, and rejection of `"TRUE"` / `"yes"` for `completed`.
2. **Gregorian leap-year & format rules**: Added explicit checks for `2026-02-30`, `2025-02-29`, `1900-02-29` (century non-leap), `2024-02-29`, `2000-02-29`, and unpadded `2026-2-5`.
3. **Faulty LLM outputs & atomic breakdown**: Added [FaultyLlmClient.java](test/parser/FaultyLlmClient.java) covering empty title, empty description, impossible date, wrong JSON field type (`"title": 12345`), malformed JSON, runtime exceptions, malformed breakdown lines, and partial invalid breakdown lines—confirming `502 BAD_GATEWAY` and `0` persisted tasks/subtasks.
4. **Idempotency call counts, conflicts, and concurrency**: Added assertions that repeated calls never invoke [FakeLlmClient.java](test/parser/FakeLlmClient.java) twice (`callCount == 1`), that `400` failures do not consume the idempotency key, and an 8-thread concurrent retry stress test.
5. **Query & HTTP transport coverage**: Added tests for `page > totalPages` returning `200` with `items: []`, `DueDateSortStrategy` with `null` due dates, custom Open/Closed filters/sorters, and live loopback `HttpServer` tests exercising `HttpLlmClient` across OpenAI, Anthropic, and Gemini wire formats plus HTTP `500` and connection-refused errors.
