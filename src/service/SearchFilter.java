package service;

import model.Task;
import model.TaskFilter;

import java.util.Locale;

/**
 * Case-insensitive substring search across task title and description.
 */
public class SearchFilter implements TaskFilter {

    private final String keywordLower;

    public SearchFilter(String keyword) {
        this.keywordLower = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean matches(Task task) {
        if (keywordLower.isEmpty()) {
            return true;
        }
        String title = task.getTitle().toLowerCase(Locale.ROOT);
        String description = task.getDescription().toLowerCase(Locale.ROOT);
        return title.contains(keywordLower) || description.contains(keywordLower);
    }
}
