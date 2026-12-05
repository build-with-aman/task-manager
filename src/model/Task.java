package model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Immutable domain entity representing a task or subtask.
 * Instances are constructed exclusively through {@link Task.Builder}.
 */
public final class Task {

    private final int id;
    private final String title;
    private final String description;
    private final boolean completed;
    private final LocalDate dueDate;
    private final Priority priority;
    private final String recurrence;
    private final Integer parentId;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Task(Builder builder) {
        this.id = builder.id;
        this.title = builder.title;
        this.description = builder.description;
        this.completed = builder.completed;
        this.dueDate = builder.dueDate;
        this.priority = builder.priority;
        this.recurrence = builder.recurrence;
        this.parentId = builder.parentId;
        this.createdAt = builder.createdAt;
        this.updatedAt = builder.updatedAt;
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public boolean isCompleted() {
        return completed;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getRecurrence() {
        return recurrence;
    }

    public Integer getParentId() {
        return parentId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Creates a new Builder pre-populated with this task's fields so callers
     * can derive an updated immutable copy without mutating the original.
     */
    public Builder toBuilder() {
        return new Builder(this.title, this.description, this.completed)
                .id(this.id)
                .dueDate(this.dueDate)
                .priority(this.priority)
                .recurrence(this.recurrence)
                .parentId(this.parentId)
                .createdAt(this.createdAt)
                .updatedAt(this.updatedAt);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Task other)) return false;
        return id == other.id
                && completed == other.completed
                && Objects.equals(title, other.title)
                && Objects.equals(description, other.description)
                && Objects.equals(dueDate, other.dueDate)
                && priority == other.priority
                && Objects.equals(recurrence, other.recurrence)
                && Objects.equals(parentId, other.parentId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, title, description, completed, dueDate, priority, recurrence, parentId);
    }

    @Override
    public String toString() {
        return "Task{"
                + "id=" + id
                + ", title='" + title + '\''
                + ", completed=" + completed
                + ", dueDate=" + dueDate
                + ", priority=" + priority
                + ", recurrence='" + recurrence + '\''
                + ", parentId=" + parentId
                + '}';
    }

    /**
     * Builder for {@link Task}. Requires {@code title}, {@code description}, and {@code completed}.
     */
    public static final class Builder {

        private final String title;
        private final String description;
        private final boolean completed;

        private int id = 0;
        private LocalDate dueDate;
        private Priority priority = Priority.MEDIUM;
        private String recurrence;
        private Integer parentId;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Builder(String title, String description, boolean completed) {
            this.title = Objects.requireNonNull(title, "title must not be null");
            this.description = Objects.requireNonNull(description, "description must not be null");
            this.completed = completed;
        }

        public Builder id(int id) {
            this.id = id;
            return this;
        }

        public Builder dueDate(LocalDate dueDate) {
            this.dueDate = dueDate;
            return this;
        }

        public Builder priority(Priority priority) {
            this.priority = priority == null ? Priority.MEDIUM : priority;
            return this;
        }

        public Builder recurrence(String recurrence) {
            this.recurrence = (recurrence == null || recurrence.isBlank()) ? null : recurrence.trim();
            return this;
        }

        public Builder parentId(Integer parentId) {
            this.parentId = parentId;
            return this;
        }

        public Builder createdAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public Task build() {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            if (this.createdAt == null) {
                this.createdAt = now;
            }
            if (this.updatedAt == null) {
                this.updatedAt = this.createdAt;
            }
            return new Task(this);
        }
    }
}
