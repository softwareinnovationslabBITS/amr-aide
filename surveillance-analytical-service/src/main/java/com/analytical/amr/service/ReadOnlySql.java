package com.analytical.amr.service;

import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.util.TablesNamesFinder;

import java.util.Locale;
import java.util.Set;

final class ReadOnlySql {
    private static final Set<String> UNSAFE_FUNCTIONS = Set.of(
            "dblink", "lo_import", "lo_export", "set_config", "current_setting",
            "nextval", "setval", "currval", "lastval");

    private ReadOnlySql() { }

    static String validate(String sql) {
        try {
            var statements = CCJSqlParserUtil.parseStatements(sql).getStatements();
            if (statements.size() != 1 || !(statements.get(0) instanceof Select select)) {
                throw new IllegalArgumentException("Only one SELECT statement is permitted");
            }
            new SafetyVisitor().getTableList(select);
            return select.toString();
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("SQL parsing failed; only read-only SELECT queries are permitted", exception);
        }
    }

    private static String normalize(String identifier) {
        return identifier.replace("\"", "").toLowerCase(Locale.ROOT);
    }

    private static class SafetyVisitor extends TablesNamesFinder {
        @Override
        public void visit(PlainSelect select) {
            if ((select.getIntoTables() != null && !select.getIntoTables().isEmpty()) || select.isForUpdate()) {
                throw new IllegalArgumentException("Writing or locking SELECT queries are not permitted");
            }
            super.visit(select);
        }

        @Override
        public void visit(Table table) {
            String name = normalize(table.getFullyQualifiedName());
            if (name.startsWith("pg_") || name.contains(".pg_") || name.startsWith("information_schema.")) {
                throw new IllegalArgumentException("System catalog access is not permitted");
            }
            super.visit(table);
        }

        @Override
        public void visit(Function function) {
            String name = normalize(function.getName());
            String leaf = name.substring(name.lastIndexOf('.') + 1);
            if (leaf.startsWith("pg_") || UNSAFE_FUNCTIONS.contains(leaf)) {
                throw new IllegalArgumentException("Unsafe database functions are not permitted");
            }
            super.visit(function);
        }

        @Override
        public void visit(NextValExpression expression) {
            throw new IllegalArgumentException("Sequence access is not permitted");
        }
    }
}
