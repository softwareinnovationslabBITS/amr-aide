package com.analytical.amr.util;

import java.sql.SQLException;
import java.util.Map;

public record SqlErrorFeedback(String sqlState, String error, boolean queryError) {
    private static final Map<String, String> ERRORS = Map.ofEntries(
            Map.entry("42804", "Expression types do not match. CASE branches must return compatible types; use explicit casts or avoid mixed types."),
            Map.entry("42883", "Function or operator argument types do not match. Check names and explicit casts against the schema."),
            Map.entry("42703", "Unknown column. Check column names and table aliases against the declared schema."),
            Map.entry("42702", "Ambiguous column. Qualify column names using their declared table aliases."),
            Map.entry("42P01", "Unknown table or alias. Use only declared schema tables and aliases."),
            Map.entry("42803", "Invalid grouping. Nonaggregated expressions must agree with GROUP BY."),
            Map.entry("42601", "Invalid SQL syntax. Check parentheses, aliases and clause ordering."),
            Map.entry("22012", "Division by zero. Use NULLIF on the denominator."));

    public static SqlErrorFeedback from(Throwable error) {
        for (int depth = 0; error != null && depth < 16; depth++, error = error.getCause()) {
            if (error instanceof SQLException sql) {
                String state = sql.getSQLState();
                if (state == null || !state.matches("[A-Z0-9]{5}")) state = "unknown";
                String reason = ERRORS.get(state);
                return new SqlErrorFeedback(state, reason == null ? "Query execution failed." : reason, reason != null);
            }
        }
        return new SqlErrorFeedback("unknown", "Query execution failed.", false);
    }
}
