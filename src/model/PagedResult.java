package model;

import java.util.Collections;
import java.util.List;

/**
 * Immutable paginated container for task query results.
 */
public final class PagedResult {

    private final List<Task> items;
    private final int page;
    private final int pageSize;
    private final int totalItems;
    private final int totalPages;

    public PagedResult(List<Task> items, int page, int pageSize, int totalItems, int totalPages) {
        this.items = Collections.unmodifiableList(List.copyOf(items));
        this.page = page;
        this.pageSize = pageSize;
        this.totalItems = totalItems;
        this.totalPages = totalPages;
    }

    public List<Task> getItems() {
        return items;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalItems() {
        return totalItems;
    }

    public int getTotalPages() {
        return totalPages;
    }
}
