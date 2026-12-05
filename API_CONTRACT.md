# Task Manager API Contract

Version: `1.0.0`  
Transport: Framework-free Java method contract (`api.TaskApi`) returning `api.ApiResponse(statusCode, jsonBody)`. Each operation maps directly to a future REST HTTP endpoint.

---

## 1. Common Conventions

### Response Wrapper (`ApiResponse`)

Every `TaskApi` method returns an `ApiResponse` containing:
- `statusCode` (`int`): HTTP status code (`200`, `201`, `400`, `404`, `422`, `500`, `502`, `503`).
- `body` (`String`): Valid UTF-8 JSON object payload.
- `toJson()`: Formats `{ "status": <statusCode>, "body": <parsedBody> }`.

### Standard Schemas

#### `Task` (Response Object)

| Field | Type | Nullable | Description |
| :--- | :--- | :--- | :--- |
| `id` | integer | No | Repository-assigned positive unique task ID. |
| `title` | string | No | Trimmed non-empty task title. |
| `description` | string | No | Trimmed non-empty task description. |
| `completed` | boolean | No | Completion flag (`true` or `false`). |
| `dueDate` | string | Yes | Calendar date in `YYYY-MM-DD` format, or `null`. |
| `priority` | string | No | One of `"LOW"`, `"MEDIUM"`, `"HIGH"`. |
| `recurrence` | string | Yes | Optional recurrence label (e.g., `"MONTHLY"`), or `null`. |
| `parentId` | integer | Yes | Parent task ID if subtask, otherwise `null`. |
| `createdAt` | string | No | ISO-8601 local timestamp (`YYYY-MM-DDTHH:mm:ss`). |
| `updatedAt` | string | No | ISO-8601 local timestamp (`YYYY-MM-DDTHH:mm:ss`). |

#### `TaskRequest` (Input DTO)

| Field | Type | Required | Validation Rule |
| :--- | :--- | :--- | :--- |
| `title` | string | Yes | Must not be `null`, empty, or whitespace-only. |
| `description` | string | Yes | Must not be `null`, empty, or whitespace-only. |
| `completed` | string | Yes | Must be strictly `"true"` or `"false"` (case-sensitive). |
| `dueDate` | string | No | If non-null and non-blank, must be strict `YYYY-MM-DD` and a valid calendar date (leap-year aware). |
| `priority` | string | Yes | Must be `"LOW"`, `"MEDIUM"`, or `"HIGH"`. |
| `recurrence` | string | No | Optional recurrence string; trimmed or stored as `null` when blank. |

---

## 2. Standard Error Contract

Every failed `TaskApi` operation (`4xx` and `5xx`) returns **exactly** this JSON structure in `body`:

```json
{
  "error": {
    "code": "STRING_ERROR_CODE",
    "message": "Human-readable summary",
    "details": [
      {
        "field": "fieldName",
        "issue": "specific validation or failure reason"
      }
    ]
  }
}
```

- `error.code`: Always a non-empty string.
- `error.message`: Always a non-empty string.
- `error.details`: Always a JSON array (`[]` when no field-specific detail applies).

### Error Code & Status Registry

| Status | Error Code | Exception Class | Trigger Conditions |
| :--- | :--- | :--- | :--- |
| `400` | `VALIDATION_ERROR` | `ValidationException` | Invalid/missing `TaskRequest` fields, invalid date (e.g. `2026-02-30`), invalid `completed` or `priority`, blank `text` in `createTaskFromText`, subtask of a subtask, breakdown of a subtask, or `page < 1` / `pageSize < 1`. |
| `404` | `NOT_FOUND` | `NotFoundException` | Referenced task or parent `id` does not exist in `TaskRepository`. |
| `422` | `CONFLICT` | `ConflictException` | An `idempotencyKey` already bound to a successful operation is reused with a different request payload, different natural-language text, different task ID, or different operation type. |
| `500` | `INTERNAL_ERROR` | `Exception` (fallback) | Any unexpected unhandled runtime error caught at the `TaskApi` boundary. |
| `502` | `BAD_GATEWAY` | `BadGatewayException` | Upstream LLM provider fails, times out, returns HTTP >= 400, returns malformed JSON / non-`title\|description` lines, returns wrong field types, or returns fields failing `TaskValidator`. |
| `503` | `SERVICE_UNAVAILABLE` | `ServiceUnavailableException` | Live LLM mode is invoked when `LLM_API_KEY` is unset or blank. |

---

## 3. Operations Specification

### `createTask`
- **Future HTTP Mapping:** `POST /tasks` (Header: `Idempotency-Key` optional)
- **Java Signature:** `ApiResponse createTask(TaskRequest request)` / `ApiResponse createTask(TaskRequest request, String idempotencyKey)`
- **Success:** `201 Created` — returns the newly created `Task` JSON object.
- **Idempotency:** If `idempotencyKey` is non-blank:
  - Same key + identical `TaskRequest` -> returns cached `201` `Task` without creating duplicates.
  - Same key + different `TaskRequest` -> `422 CONFLICT`.
  - Validation errors (`400`) are **not** cached, allowing the caller to fix input and retry with the same key.
- **Errors:** `400 VALIDATION_ERROR`, `422 CONFLICT`, `500 INTERNAL_ERROR`.

---

### `getTask`
- **Future HTTP Mapping:** `GET /tasks/{id}`
- **Java Signature:** `ApiResponse getTask(int id)`
- **Success:** `200 OK` — returns the matching `Task` JSON object.
- **Errors:** `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `listTasks`
- **Future HTTP Mapping:** `GET /tasks`
- **Java Signature:** `ApiResponse listTasks()`
- **Success:** `200 OK` — returns `{ "tasks": [Task, ...], "count": <int> }`.
- **Errors:** `500 INTERNAL_ERROR`.

---

### `queryTasks`
- **Future HTTP Mapping:** `GET /tasks?completed=...&priority=...&search=...&dueAfter=...&dueBefore=...&parentId=...&topLevelOnly=...&sort=...&page=...&pageSize=...`
- **Java Signature:** `ApiResponse queryTasks(TaskQuery query)`
- **Success:** `200 OK` — returns:
  ```json
  {
    "items": [],
    "page": 1,
    "pageSize": 10,
    "totalItems": 0,
    "totalPages": 0
  }
  ```
- **Boundary Behavior:**
  - `page` beyond `totalPages` returns `200 OK` with `"items": []` and accurate `totalItems` / `totalPages`.
  - `page < 1` or `pageSize < 1` returns `400 VALIDATION_ERROR`.
- **Errors:** `400 VALIDATION_ERROR`, `500 INTERNAL_ERROR`.

---

### `updateTask`
- **Future HTTP Mapping:** `PUT /tasks/{id}`
- **Java Signature:** `ApiResponse updateTask(int id, TaskRequest request)`
- **Success:** `200 OK` — replaces mutable task fields while preserving `id`, `parentId`, and `createdAt`. Emits `UPDATED` (and `COMPLETED` if `completed` transitioned `false -> true`).
- **Errors:** `400 VALIDATION_ERROR`, `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `completeTask`
- **Future HTTP Mapping:** `PATCH /tasks/{id}/complete`
- **Java Signature:** `ApiResponse completeTask(int id)`
- **Success:** `200 OK` — sets `completed = true`, updates `updatedAt`, emits `COMPLETED`, and returns the updated `Task`.
- **Errors:** `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `deleteTask`
- **Future HTTP Mapping:** `DELETE /tasks/{id}`
- **Java Signature:** `ApiResponse deleteTask(int id)`
- **Success:** `200 OK` — deletes the task and all direct subtasks (`parentId == id`), emits `DELETED` for each removed task, and returns:
  ```json
  {
    "deletedId": 4,
    "deletedSubtaskIds": [6, 7, 8],
    "totalDeleted": 4
  }
  ```
- **Errors:** `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `createTaskFromText`
- **Future HTTP Mapping:** `POST /tasks/parse` (Header: `Idempotency-Key` optional)
- **Java Signature:** `ApiResponse createTaskFromText(String text)` / `ApiResponse createTaskFromText(String text, String idempotencyKey)`
- **Success:** `201 Created` — parses natural-language text via configured `TaskParser`, validates resulting fields through `TaskValidator`, saves the `Task`, and emits `CREATED`.
- **Idempotency:** Same key + identical `text` returns stored `201` `Task` without re-invoking the parser/LLM; different `text` returns `422 CONFLICT`.
- **Errors:**
  - `400 VALIDATION_ERROR`: caller supplied null or blank `text`.
  - `422 CONFLICT`: idempotency key conflict.
  - `502 BAD_GATEWAY`: LLM/network error, malformed output, wrong JSON field types, or output failing `TaskValidator` (nothing saved).
  - `503 SERVICE_UNAVAILABLE`: live LLM mode without `LLM_API_KEY`.
  - `500 INTERNAL_ERROR`.

---

### `createSubtask`
- **Future HTTP Mapping:** `POST /tasks/{parentId}/subtasks`
- **Java Signature:** `ApiResponse createSubtask(int parentId, TaskRequest request)`
- **Success:** `201 Created` — creates a task with `parentId` set and emits `CREATED`.
- **Rules:** A subtask (`parent.parentId != null`) cannot have subtasks (`400 VALIDATION_ERROR`).
- **Errors:** `400 VALIDATION_ERROR`, `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `listSubtasks`
- **Future HTTP Mapping:** `GET /tasks/{parentId}/subtasks`
- **Java Signature:** `ApiResponse listSubtasks(int parentId)`
- **Success:** `200 OK` — returns `{ "parentId": <int>, "subtasks": [Task, ...], "count": <int> }`.
- **Errors:** `404 NOT_FOUND`, `500 INTERNAL_ERROR`.

---

### `breakDownTask`
- **Future HTTP Mapping:** `POST /tasks/{id}/breakdown` (Header: `Idempotency-Key` optional)
- **Java Signature:** `ApiResponse breakDownTask(int id)` / `ApiResponse breakDownTask(int id, String idempotencyKey)`
- **Success:** `201 Created` — generates subtask requests via `BreakdownStrategy`, validates **all** candidates before saving any, persists them with `parentId = id`, emits `CREATED` per subtask, and returns:
  ```json
  {
    "parentId": 4,
    "subtasks": [],
    "count": 3
  }
  ```
- **Idempotency:** Same key + same `id` returns cached `201` result without re-invoking the strategy/LLM; same key + different `id` returns `422 CONFLICT`.
- **Atomicity:** If any candidate subtask fails validation or the LLM fails, **zero** subtasks are saved (`502 BAD_GATEWAY`).
- **Errors:** `400 VALIDATION_ERROR` (task is itself a subtask), `404 NOT_FOUND`, `422 CONFLICT`, `502 BAD_GATEWAY`, `503 SERVICE_UNAVAILABLE`, `500 INTERNAL_ERROR`.
