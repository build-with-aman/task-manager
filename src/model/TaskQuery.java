package model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable query specification for filtering, searching, sorting, and paginating tasks.
 * All fields are optional and configured via {@link TaskQuery.Builder}.
 */
public final class TaskQuery {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_PAGE_SIZE = 10;

    private final Boolean completed;
    private final Priority priority;
    private final String search;
    private final LocalDate dueAfter;
    private final LocalDate dueBefore;
    private final Integer parentId;
    private final boolean topLevelOnly;
    private final List<TaskFilter> customFilters;
    private final SortStrategy sortStrategy;
    private final int page;
    private final int pageSize;

    private TaskQuery(Builder builder) {
        this.completed = builder.completed;
        this.priority = builder.priority;
        this.search = builder.search;
        this.dueAfter = builder.dueAfter;
        this.dueBefore = builder.dueBefore;
        this.parentId = builder.parentId;
        this.topLevelOnly = builder.topLevelOnly;
        this.customFilters = Collections.unmodifiableList(new ArrayList<>(builder.customFilters));
        this.sortStrategy = builder.sortStrategy;
        this.page = builder.page;
        this.pageSize = builder.pageSize;
    }

    public Boolean getCompleted() {
        return completed;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getSearch() {
        return search;
    }

    public LocalDate getDueAfter() {
        return dueAfter;
    }

    public LocalDate getDueBefore() {
        return dueBefore;
    }

    public Integer getParentId() {
        return parentId;
    }

    public boolean isTopLevelOnly() {
        return topLevelOnly;
    }

    public List<TaskFilter> getCustomFilters() {
        return customFilters;
    }

    public SortStrategy getSortStrategy() {
        return sortStrategy;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public static final class Builder {

        private Boolean completed;
        private Priority priority;
        private String search;
        private LocalDate dueAfter;
        private LocalDate dueBefore;
        private Integer parentId;
        private boolean topLevelOnly = false;
        private final List<TaskFilter> customFilters = new ArrayList<>();
        private SortStrategy sortStrategy;
        private int page = DEFAULT_PAGE;
        private int pageSize = DEFAULT_PAGE_SIZE;

        public Builder completed(Boolean completed) {
            this.completed = completed;
            return this;
        }

        public Builder priority(Priority priority) {
            this.priority = priority;
            return this;
        }

        public Builder search(String search) {
            this.search = search;
            return this;
        }

        public Builder dueAfter(LocalDate dueAfter) {
            this.dueAfter = dueAfter;
            return this;
        }

        public Builder dueBefore(LocalDate dueBefore) {
            this.dueBefore = dueBefore;
            return this;
        }

        public Builder parentId(Integer parentId) {
            this.parentId = parentId;
            return this;
        }

        public Builder topLevelOnly(boolean topLevelOnly) {
            this.topLevelOnly = topLevelOnly;
            return this;
        }

        public Builder addFilter(TaskFilter filter) {
            if (filter != null) {
                this.customFilters.add(filter);
            }
            return this;
        }

        public Builder sortBy(SortStrategy sortStrategy) {
            this.sortStrategy = sortStrategy;
            return this;
        }

        public Builder page(int page) {
            this.page = page;
            return this;
        }

        public Builder pageSize(int pageSize) {
            this.pageSize = pageSize;
            return this;
        }

        public TaskQuery build() {
            return new TaskQuery(this);
        }
    }
}
