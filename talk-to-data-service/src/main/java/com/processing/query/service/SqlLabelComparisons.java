package com.processing.query.service;

import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.SelectExpressionItem;
import net.sf.jsqlparser.statement.select.SubSelect;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Normalizes label predicates without changing identifiers or column-to-column joins. */
final class SqlLabelComparisons {
    private SqlLabelComparisons() {}

    static void normalize(List<PlainSelect> selects, SchemaMetadataResponse schema, List<String> warnings) {
        Map<String, Map<String, SchemaColumn>> tables = new HashMap<>();
        for (var table : schema.getTables()) {
            Map<String, SchemaColumn> columns = new HashMap<>();
            if (table.getColumns() != null) {
                for (var column : table.getColumns()) columns.put(key(column.getName()), column);
            }
            tables.put(key(table.getName()), columns);
        }
        boolean[] changed = {false};
        for (var select : selects) {
            Map<String, String> aliases = new HashMap<>();
            if (select.getFromItem() instanceof Table table) register(table, aliases);
            if (select.getJoins() != null) {
                for (var join : select.getJoins()) {
                    if (join.getRightItem() instanceof Table table) register(table, aliases);
                }
            }
            var visitor = new ExpressionVisitorAdapter() {
                @Override
                public void visit(SubSelect subSelect) {
                    // Each SELECT resolves its own aliases.
                }

                @Override
                public void visit(AnalyticExpression analytic) {
                    if (analytic.getExpression() != null) analytic.getExpression().accept(this);
                    if (analytic.getDefaultValue() != null) analytic.getDefaultValue().accept(this);
                    if (analytic.getOffset() != null) analytic.getOffset().accept(this);
                    if (analytic.getFilterExpression() != null) analytic.getFilterExpression().accept(this);
                    if (analytic.getPartitionExpressionList() != null
                            && analytic.getPartitionExpressionList().getExpressions() != null) {
                        for (var part : analytic.getPartitionExpressionList().getExpressions()) part.accept(this);
                    }
                    if (analytic.getOrderByElements() != null) {
                        for (var order : analytic.getOrderByElements()) order.getExpression().accept(this);
                    }
                }

                @Override
                public void visit(EqualsTo equality) {
                    super.visit(equality);
                    if ((label(equality.getLeftExpression(), aliases, tables, schema)
                            && equality.getRightExpression() instanceof StringValue)
                            || (label(equality.getRightExpression(), aliases, tables, schema)
                            && equality.getLeftExpression() instanceof StringValue)) {
                        equality.setLeftExpression(lower(equality.getLeftExpression()));
                        equality.setRightExpression(lower(equality.getRightExpression()));
                        changed[0] = true;
                    }
                }

                @Override
                public void visit(InExpression in) {
                    super.visit(in);
                    if (label(in.getLeftExpression(), aliases, tables, schema)
                            && in.getRightItemsList() instanceof ExpressionList items
                            && items.getExpressions().stream().allMatch(StringValue.class::isInstance)) {
                        in.setLeftExpression(lower(in.getLeftExpression()));
                        items.setExpressions(items.getExpressions().stream()
                                .map(SqlLabelComparisons::lower).toList());
                        changed[0] = true;
                    }
                }
            };
            if (select.getWhere() != null) select.getWhere().accept(visitor);
            if (select.getHaving() != null) select.getHaving().accept(visitor);
            if (select.getJoins() != null) {
                for (var join : select.getJoins()) {
                    if (join.getOnExpressions() != null) {
                        for (var on : join.getOnExpressions()) on.accept(visitor);
                    }
                }
            }
            for (var item : select.getSelectItems()) {
                if (item instanceof SelectExpressionItem expression) expression.getExpression().accept(visitor);
            }
        }
        if (changed[0]) warnings.add("Text-label comparisons use case-insensitive equality.");
    }

    private static boolean label(Expression expression, Map<String, String> aliases,
            Map<String, Map<String, SchemaColumn>> tables, SchemaMetadataResponse schema) {
        if (!(expression instanceof Column column)) return false;
        String name = key(column.getColumnName());
        if (name.equals("id") || name.endsWith("_id")) return false;
        String qualifier = column.getTable() == null ? "" : key(column.getTable().getName());
        if (!qualifier.isEmpty() && !aliases.containsKey(qualifier)) return false;
        String table = aliases.get(qualifier);
        if (table == null) {
            var candidates = aliases.values().stream().distinct()
                    .filter(candidate -> tables.getOrDefault(candidate, Map.of()).containsKey(name)).toList();
            if (candidates.size() != 1) return false;
            table = candidates.get(0);
        }
        var metadata = tables.getOrDefault(table, Map.of()).get(name);
        if (metadata == null || metadata.isPrimaryKey() || metadata.getDataType() == null) return false;
        if (schema.getRelationships() != null) {
            for (var relationship : schema.getRelationships()) {
                if ((table.equals(key(relationship.getTable())) && name.equals(key(relationship.getColumn())))
                        || (table.equals(key(relationship.getReferencedTable()))
                        && name.equals(key(relationship.getReferencedColumn())))) return false;
            }
        }
        String type = key(metadata.getDataType());
        return type.contains("char") || type.equals("text");
    }

    private static void register(Table table, Map<String, String> aliases) {
        String name = key(table.getName());
        aliases.put(name, name);
        if (table.getAlias() != null) aliases.put(key(table.getAlias().getName()), name);
    }

    private static Expression lower(Expression expression) {
        var function = new Function();
        function.setName("LOWER");
        function.setParameters(new ExpressionList(List.of(expression)));
        return function;
    }

    private static String key(String value) {
        return value == null ? "" : value.replace("\"", "").toLowerCase(Locale.ROOT);
    }
}
