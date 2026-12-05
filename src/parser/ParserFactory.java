package parser;

/**
 * Factory for creating {@link TaskParser} and {@link BreakdownStrategy} instances
 * based on API key availability, explicit mode selection, or injected {@link LlmClient} doubles.
 */
public final class ParserFactory {

    public enum Mode {
        AUTO,
        LLM,
        RULE_BASED
    }

    private ParserFactory() {
    }

    public static boolean hasApiKey() {
        String key = System.getenv("LLM_API_KEY");
        return key != null && !key.isBlank();
    }

    public static TaskParser createTaskParser() {
        return createTaskParser(Mode.AUTO);
    }

    public static TaskParser createTaskParser(Mode mode) {
        return switch (mode) {
            case LLM -> new LlmTaskParser(new HttpLlmClient());
            case RULE_BASED -> new RuleBasedTaskParser();
            case AUTO -> hasApiKey() ? new LlmTaskParser(new HttpLlmClient()) : new RuleBasedTaskParser();
        };
    }

    public static TaskParser createTaskParser(LlmClient client) {
        return new LlmTaskParser(client);
    }

    public static TaskParser createLlmTaskParser() {
        return createTaskParser(Mode.LLM);
    }

    public static TaskParser createRuleBasedTaskParser() {
        return createTaskParser(Mode.RULE_BASED);
    }

    public static BreakdownStrategy createBreakdownStrategy() {
        return createBreakdownStrategy(Mode.AUTO);
    }

    public static BreakdownStrategy createBreakdownStrategy(Mode mode) {
        return switch (mode) {
            case LLM -> new LlmBreakdownStrategy(new HttpLlmClient());
            case RULE_BASED -> new RuleBasedBreakdownStrategy();
            case AUTO -> hasApiKey() ? new LlmBreakdownStrategy(new HttpLlmClient()) : new RuleBasedBreakdownStrategy();
        };
    }

    public static BreakdownStrategy createBreakdownStrategy(LlmClient client) {
        return new LlmBreakdownStrategy(client);
    }

    public static BreakdownStrategy createLlmBreakdownStrategy() {
        return createBreakdownStrategy(Mode.LLM);
    }

    public static BreakdownStrategy createRuleBasedBreakdownStrategy() {
        return createBreakdownStrategy(Mode.RULE_BASED);
    }
}
