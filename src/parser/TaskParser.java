package parser;

/**
 * Strategy interface for converting plain-English text into a {@link ParsedTask}.
 */
public interface TaskParser {

    /**
     * Parses natural-language task text into structured task fields.
     *
     * @param text  user-supplied plain-English task description
     * @param today reference date in YYYY-MM-DD format for resolving relative dates
     * @return parsed task structure
     */
    ParsedTask parse(String text, String today);
}
