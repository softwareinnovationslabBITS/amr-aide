package com.processing.query.service;

import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import com.processing.query.dto.SqlValidationResult;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.OrderByElement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectBody;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.select.SelectExpressionItem;
import net.sf.jsqlparser.statement.select.SelectVisitorAdapter;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.SubSelect;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.IsBooleanExpression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class SqlValidator {
    private static final Pattern UNSAFE_FUNCTION_PATTERN = Pattern.compile(
            "(?i)(\\b\"?pg_[a-z0-9_]+\"?\\s*\\(|\\b(lo_import|lo_export|dblink|set_config|current_setting|nextval|setval|currval|lastval)\\s*\\()");

    public SqlValidationResult validate(String sql, SchemaMetadataResponse schema, int maxRows) {
        return validate(sql, schema, maxRows, false);
    }

    SqlValidationResult validate(String sql, SchemaMetadataResponse schema, int maxRows,
                                 boolean requiresBothDrugs) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("SQL must be provided");
        }
        if (schema == null || schema.getTables() == null || schema.getTables().isEmpty()) {
            throw new IllegalArgumentException("Schema metadata is unavailable");
        }

        String normalizedSql = sanitizeSql(sql);
        if (UNSAFE_FUNCTION_PATTERN.matcher(normalizedSql).find()) {
            throw new IllegalArgumentException("Unsafe database functions are not permitted");
        }
        if (normalizedSql.contains("?")) {
            throw new IllegalArgumentException("SQL contains unsupported parameter placeholder '?'. Use explicit literal values or subqueries.");
        }
        Statement statement;
        try {
            statement = CCJSqlParserUtil.parse(normalizedSql);
        } catch (Exception exc) {
            throw new IllegalArgumentException("SQL parsing failed: " + exc.getMessage());
        }

        if (!(statement instanceof Select)) {
            throw new IllegalArgumentException("Only SELECT queries are permitted");
        }

        List<String> warnings = new ArrayList<>();

        Select select = (Select) statement;
        SelectBody selectBody = select.getSelectBody();
        List<PlainSelect> allPlainSelects = extractPlainSelects(selectBody);
        if (select.getWithItemsList() != null) {
            for (WithItem item : select.getWithItemsList()) {
                if (item.getSubSelect() != null) allPlainSelects.addAll(extractPlainSelects(item.getSubSelect().getSelectBody()));
            }
        }
        if (allPlainSelects.isEmpty()) {
            throw new IllegalArgumentException("Invalid query structure: no SELECT statements found");
        }

        for (PlainSelect plainSelect : allPlainSelects) {
            if (plainSelect.getSelectItems() != null) {
                for (SelectItem item : plainSelect.getSelectItems()) {
                    if (item instanceof net.sf.jsqlparser.statement.select.AllColumns || 
                        item instanceof net.sf.jsqlparser.statement.select.AllTableColumns) {
                        throw new IllegalArgumentException("SELECT * queries are rejected. Please specify explicit columns.");
                    }
                }
            }
        }

        Set<String> allowedTables = schema.getTables().stream()
                .map(table -> table.getName().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        Map<String, Set<String>> columnsByTable = buildColumnIndex(schema);
        enforceActiveDatasetVisibility(allPlainSelects, columnsByTable);

        Set<String> cteAndSubqueryNames = new HashSet<>();
        if (select.getWithItemsList() != null) {
            for (WithItem withItem : select.getWithItemsList()) {
                cteAndSubqueryNames.add(withItem.getName().toLowerCase(Locale.ROOT));
            }
        }
        for (PlainSelect plainSelect : allPlainSelects) {
            if (plainSelect.getFromItem() instanceof SubSelect subSelect && subSelect.getAlias() != null) {
                cteAndSubqueryNames.add(subSelect.getAlias().getName().toLowerCase(Locale.ROOT));
            }
            if (plainSelect.getJoins() != null) {
                for (Join join : plainSelect.getJoins()) {
                    if (join.getRightItem() instanceof SubSelect subSelect && subSelect.getAlias() != null) {
                        cteAndSubqueryNames.add(subSelect.getAlias().getName().toLowerCase(Locale.ROOT));
                    }
                }
            }
        }

        DerivedQueryColumns.add(select, allPlainSelects, columnsByTable);
        List<String> tableNames = new ArrayList<>();
        for (PlainSelect plainSelect : allPlainSelects) {
            collectTableName(plainSelect.getFromItem(), tableNames);
            if (plainSelect.getJoins() != null) {
                for (Join join : plainSelect.getJoins()) {
                    collectTableName(join.getRightItem(), tableNames);
                }
            }
        }
        if (tableNames.isEmpty()) {
            throw new IllegalArgumentException("Queries without tables are not permitted. A valid domain table must be referenced.");
        }
        for (String tableName : tableNames) {
            String lowerName = tableName.toLowerCase(Locale.ROOT);
            if (cteAndSubqueryNames.contains(lowerName)) {
                continue;
            }
            if (!allowedTables.contains(lowerName)) {
                throw new IllegalArgumentException("Unknown table referenced: " + tableName);
            }
        }

        List<Column> columns = collectColumns(allPlainSelects);
        Map<String, String> aliasMap = collectAliasMap(allPlainSelects);
        Set<String> selectAliases = collectSelectAliases(allPlainSelects);

        for (Column column : columns) {
            String columnName = column.getColumnName();
            String colLower = columnName.toLowerCase(Locale.ROOT);
            if ("true".equals(colLower) || "false".equals(colLower) || "null".equals(colLower)) {
                continue;
            }
            if (selectAliases.contains(colLower)) {
                continue;
            }
            String rawTable = column.getTable() != null ? column.getTable().getName() : null;
            String resolvedTable = resolveTableName(rawTable, aliasMap);

            if (resolvedTable != null) {
                validateQualifiedColumn(resolvedTable, columnName, columnsByTable);
            } else {
                int queryMatches = countColumnMatchesInTables(columnName, tableNames, columnsByTable);
                int totalMatches = countColumnMatches(columnName, columnsByTable);
                if (totalMatches == 0) {
                    throw new IllegalArgumentException("Unknown column referenced: " + columnName);
                }
                if (queryMatches > 1) {
                    String warningMsg = "Ambiguous column reference: " + columnName;
                    if (!warnings.contains(warningMsg)) {
                        warnings.add(warningMsg);
                    }
                }
            }
        }

        for (PlainSelect query : allPlainSelects) {
            validateCultureGrouping(query);
        }

        if (requiresBothDrugs && allPlainSelects.stream().noneMatch(this::qualifiesBothDrugs)) {
            throw new IllegalArgumentException(
                    "For resistance to both drugs, filter the two requested drugs with IN and combine filters with AND, "
                            + "group by job_id, patient_id, culture_order_id, and require "
                            + "HAVING COUNT(DISTINCT antibiotic_id) = 2 before counting cultures.");
        }

        SqlLabelComparisons.normalize(allPlainSelects, schema, warnings);
        SqlAliases.quote(allPlainSelects, columns);
        String limitedSql = ensureLimit(select, maxRows, warnings);

        return SqlValidationResult.builder()
                .sql(limitedSql)
                .warnings(warnings)
                .build();
    }

    private void collectTableName(net.sf.jsqlparser.statement.select.FromItem fromItem, List<String> tableNames) {
        if (fromItem instanceof Table table) {
            tableNames.add(table.getName());
        }
    }

    private List<PlainSelect> extractPlainSelects(SelectBody selectBody) {
        List<PlainSelect> list = new ArrayList<>();
        if (selectBody instanceof PlainSelect plainSelect) {
            list.add(plainSelect);
            if (plainSelect.getFromItem() instanceof SubSelect subSelect) list.addAll(extractPlainSelects(subSelect.getSelectBody()));
            if (plainSelect.getJoins() != null) for (Join join : plainSelect.getJoins()) {
                if (join.getRightItem() instanceof SubSelect subSelect) list.addAll(extractPlainSelects(subSelect.getSelectBody()));
                extractExpressionSubselects(join.getOnExpression(), list);
            }
            if (plainSelect.getSelectItems() != null) for (SelectItem item : plainSelect.getSelectItems()) {
                if (item instanceof SelectExpressionItem selected) extractExpressionSubselects(selected.getExpression(), list);
            }
            extractExpressionSubselects(plainSelect.getWhere(), list);
            extractExpressionSubselects(plainSelect.getHaving(), list);
            if (plainSelect.getGroupBy() != null && plainSelect.getGroupBy().getGroupByExpressions() != null) {
                for (Expression expression : plainSelect.getGroupBy().getGroupByExpressions()) extractExpressionSubselects(expression, list);
            }
            if (plainSelect.getOrderByElements() != null) {
                for (OrderByElement element : plainSelect.getOrderByElements()) extractExpressionSubselects(element.getExpression(), list);
            }
        } else if (selectBody instanceof SetOperationList setOperationList) {
            if (setOperationList.getSelects() != null) {
                for (SelectBody child : setOperationList.getSelects()) {
                    list.addAll(extractPlainSelects(child));
                }
            }
        }
        return list;
    }

    private void extractExpressionSubselects(Expression expression, List<PlainSelect> selects) {
        if (expression == null) return;
        expression.accept(new ExpressionVisitorAdapter() {
            @Override
            public void visit(SubSelect subSelect) {
                selects.addAll(extractPlainSelects(subSelect.getSelectBody()));
            }

            @Override
            public void visit(net.sf.jsqlparser.expression.AnalyticExpression analytic) {
                if (analytic.getExpression() != null) analytic.getExpression().accept(this);
                if (analytic.getDefaultValue() != null) analytic.getDefaultValue().accept(this);
                if (analytic.getOffset() != null) analytic.getOffset().accept(this);
                if (analytic.getFilterExpression() != null) analytic.getFilterExpression().accept(this);
                if (analytic.getPartitionExpressionList() != null
                        && analytic.getPartitionExpressionList().getExpressions() != null) {
                    for (Expression part : analytic.getPartitionExpressionList().getExpressions()) {
                        if (part != null) part.accept(this);
                    }
                }
                if (analytic.getOrderByElements() != null) {
                    for (OrderByElement order : analytic.getOrderByElements()) {
                        if (order.getExpression() != null) order.getExpression().accept(this);
                    }
                }
            }
        });
    }

    private String sanitizeSql(String sql) {
        if (sql == null || sql.isBlank()) {
            return "";
        }
        String trimmed = sql.trim();
        trimmed = trimmed.replaceAll("(?i)```sql|```json|```", "").trim();
        // Strip SQL comments to prevent limit and filter bypass
        trimmed = trimmed.replaceAll("(?s)/\\*.*?\\*/", " ");
        trimmed = trimmed.replaceAll("--[^\r\n]*", " ");
        // Remove Java / C# string concatenation operators if present
        if (trimmed.contains("\" ||") || trimmed.contains("|| \"") || trimmed.contains("\" +") || trimmed.contains("+ \"")) {
            trimmed = trimmed.replaceAll("\\|\\|", " ").replaceAll("\\+", " ");
        }
        // Strip outer wrapping quotes if LLM enclosed the SQL string in quotes
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() > 1) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        trimmed = trimmed.replace("\\'", "'");
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        return trimmed.trim();
    }

    private Map<String, Set<String>> buildColumnIndex(SchemaMetadataResponse schema) {
        Map<String, Set<String>> index = new HashMap<>();
        for (SchemaTable table : schema.getTables()) {
            if (table.getName() == null || table.getColumns() == null) {
                continue;
            }
            Set<String> columns = table.getColumns().stream()
                    .map(SchemaColumn::getName)
                    .filter(name -> name != null && !name.isBlank())
                    .map(name -> name.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            index.put(table.getName().toLowerCase(Locale.ROOT), columns);
        }
        return index;
    }

    private List<Column> collectColumns(List<PlainSelect> plainSelects) {
        List<Column> columns = new ArrayList<>();
        ColumnCollectingVisitor visitor = new ColumnCollectingVisitor(columns);

        for (PlainSelect plainSelect : plainSelects) {
            if (plainSelect.getSelectItems() != null) {
                for (SelectItem item : plainSelect.getSelectItems()) {
                    if (item instanceof SelectExpressionItem selectExpressionItem) {
                        addExpression(selectExpressionItem.getExpression(), visitor);
                    }
                }
            }
            addExpression(plainSelect.getWhere(), visitor);
            addExpression(plainSelect.getHaving(), visitor);
            if (plainSelect.getGroupBy() != null && plainSelect.getGroupBy().getGroupByExpressions() != null) {
                for (Expression expression : plainSelect.getGroupBy().getGroupByExpressions()) {
                    addExpression(expression, visitor);
                }
            }
            if (plainSelect.getOrderByElements() != null) {
                for (OrderByElement element : plainSelect.getOrderByElements()) {
                    addExpression(element.getExpression(), visitor);
                }
            }
            if (plainSelect.getJoins() != null) {
                for (Join join : plainSelect.getJoins()) {
                    addExpression(join.getOnExpression(), visitor);
                }
            }
        }

        return columns;
    }

    private void addExpression(Expression expression, ColumnCollectingVisitor visitor) {
        if (expression != null) {
            expression.accept(visitor);
        }
    }

    private Map<String, String> collectAliasMap(List<PlainSelect> plainSelects) {
        Map<String, String> aliasMap = new HashMap<>();
        for (PlainSelect plainSelect : plainSelects) {
            addAliasFromTable(plainSelect.getFromItem(), aliasMap);
            if (plainSelect.getJoins() != null) {
                for (Join join : plainSelect.getJoins()) {
                    addAliasFromTable(join.getRightItem(), aliasMap);
                }
            }
        }
        return aliasMap;
    }

    private Set<String> collectSelectAliases(List<PlainSelect> plainSelects) {
        Set<String> selectAliases = new java.util.HashSet<>();
        for (PlainSelect plainSelect : plainSelects) {
            if (plainSelect.getSelectItems() != null) {
                for (SelectItem item : plainSelect.getSelectItems()) {
                    if (item instanceof SelectExpressionItem selectExpressionItem) {
                        if (selectExpressionItem.getAlias() != null && selectExpressionItem.getAlias().getName() != null) {
                            selectAliases.add(selectExpressionItem.getAlias().getName().toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
        }

        return selectAliases;
    }

    private void addAliasFromTable(Object fromItem, Map<String, String> aliasMap) {
        if (fromItem instanceof Table table) {
            String tableName = table.getName();
            aliasMap.put(tableName.toLowerCase(Locale.ROOT), tableName);
            if (table.getAlias() != null && table.getAlias().getName() != null) {
                aliasMap.put(table.getAlias().getName().toLowerCase(Locale.ROOT), tableName);
            }
        }
    }

    private String resolveTableName(String rawTable, Map<String, String> aliasMap) {
        if (rawTable == null || rawTable.isBlank()) {
            return null;
        }
        String key = rawTable.toLowerCase(Locale.ROOT);
        return aliasMap.getOrDefault(key, rawTable);
    }

    private void validateQualifiedColumn(String tableName, String columnName, Map<String, Set<String>> columnsByTable) {
        Set<String> columns = columnsByTable.get(tableName.toLowerCase(Locale.ROOT));
        if (columns == null) {
            throw new IllegalArgumentException("Unknown table referenced: " + tableName);
        }
        if (!columns.contains(columnName.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Unknown column referenced: " + tableName + "." + columnName);
        }
    }

    private int countColumnMatchesInTables(String columnName, List<String> queryTables, Map<String, Set<String>> columnsByTable) {
        if (queryTables == null || queryTables.isEmpty()) {
            return 0;
        }
        String target = columnName.toLowerCase(Locale.ROOT);
        int matches = 0;
        for (String table : queryTables) {
            Set<String> columns = columnsByTable.get(table.toLowerCase(Locale.ROOT));
            if (columns != null && columns.contains(target)) {
                matches++;
            }
        }
        return matches;
    }

    private int countColumnMatches(String columnName, Map<String, Set<String>> columnsByTable) {
        String target = columnName.toLowerCase(Locale.ROOT);
        int matches = 0;
        for (Set<String> columns : columnsByTable.values()) {
            if (columns.contains(target)) {
                matches++;
            }
        }
        return matches;
    }

    private void enforceActiveDatasetVisibility(List<PlainSelect> selects, Map<String, Set<String>> columnsByTable) {
        for (PlainSelect plain : selects) {
            if (plain.getFromItem() instanceof Table table) {
                Expression predicate = activePredicate(table, columnsByTable);
                if (predicate != null) plain.setWhere(and(plain.getWhere(), predicate));
            }
            if (plain.getJoins() == null) continue;
            for (Join join : plain.getJoins()) {
                if (join.isRight() || join.isFull()) {
                    throw new IllegalArgumentException("RIGHT and FULL joins are not permitted in dataset-filtered queries");
                }
                if (!(join.getRightItem() instanceof Table table)) continue;
                Expression predicate = activePredicate(table, columnsByTable);
                if (predicate == null) continue;
                if ((join.isLeft() || join.isRight() || join.isOuter()) && join.getOnExpression() != null) {
                    join.setOnExpression(and(join.getOnExpression(), predicate));
                } else {
                    plain.setWhere(and(plain.getWhere(), predicate));
                }
            }
        }
    }

    private Expression activePredicate(Table table, Map<String, Set<String>> columnsByTable) {
        Set<String> columns = columnsByTable.get(table.getName().toLowerCase(Locale.ROOT));
        if (columns == null || !columns.contains("is_active")) return null;
        Table reference = new Table();
        reference.setName(table.getAlias() == null ? table.getName() : table.getAlias().getName());
        IsBooleanExpression active = new IsBooleanExpression();
        active.setLeftExpression(new Column(reference, "is_active"));
        active.setIsTrue(true);
        return active;
    }

    private Expression and(Expression existing, Expression extra) {
        if (existing == null) return extra;
        return new AndExpression(new net.sf.jsqlparser.expression.Parenthesis(existing), extra);
    }

    private static final Set<String> CULTURE_KEY = Set.of("job_id", "patient_id", "culture_order_id");

    private boolean qualifiesBothDrugs(PlainSelect query) {
        if (!(query.getFromItem() instanceof Table table)
                || !"fact_amr".equalsIgnoreCase(table.getName().replace("\"", ""))
                || query.getWhere() == null || query.getHaving() == null) return false;
        String having = query.getHaving().toString().replace("\"", "").replaceAll("\\s+", "");
        String predicates = query.getWhere().toString();
        return !predicates.matches("(?is).*\\bOR\\b.*")
                && predicates.matches("(?is).*\\b(?:antibiotic_id|antibiotic_name)\\b.*?\\bIN\\s*\\(.*")
                && CULTURE_KEY.equals(groupingColumns(query))
                && having.matches("(?i)COUNT\\(DISTINCT(?:[a-z_][a-z_0-9]*\\.)?antibiotic_(?:id|name)\\)=2");
    }

    private Set<String> groupingColumns(PlainSelect query) {
        if (query.getGroupBy() == null) return Set.of();
        return query.getGroupBy().getGroupByExpressions().stream()
                .filter(Column.class::isInstance).map(Column.class::cast)
                .map(column -> column.getColumnName().replace("\"", "").toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    private void validateCultureGrouping(PlainSelect query) {
        if (!(query.getFromItem() instanceof Table table)
                || !"fact_amr".equalsIgnoreCase(table.getName())
                || query.getGroupBy() == null || query.getHaving() == null) return;
        String having = query.getHaving().toString().toLowerCase(Locale.ROOT);
        if (!having.contains("antibiotic_id") && !having.contains("antibiotic_name")) return;
        Set<String> grouping = groupingColumns(query);
        if (grouping.contains("culture_order_id") && !CULTURE_KEY.equals(grouping)) {
            throw new IllegalArgumentException("Qualify cultures by grouping only on job_id, patient_id and culture_order_id. Apply organism conditions before grouping.");
        }
    }

    private String ensureLimit(Select select, int maxRows, List<String> warnings) {
        SelectBody selectBody = select.getSelectBody();
        if (selectBody instanceof PlainSelect plainSelect) {
            clampLimit(plainSelect.getLimit(), plainSelect::setLimit, maxRows, warnings);
        } else if (selectBody instanceof SetOperationList setOperationList) {
            clampLimit(setOperationList.getLimit(), setOperationList::setLimit, maxRows, warnings);
        } else {
            throw new IllegalArgumentException("Unsupported result query structure");
        }
        return select.toString();
    }

    private void clampLimit(Limit existing, java.util.function.Consumer<Limit> setter,
                            int maxRows, List<String> warnings) {
        if (existing == null) {
            Limit limit = new Limit();
            limit.setRowCount(new LongValue(maxRows));
            setter.accept(limit);
            warnings.add("Results limited to " + maxRows + " rows");
            return;
        }
        if (existing.getRowCount() instanceof LongValue requested && requested.getValue() > maxRows) {
            existing.setRowCount(new LongValue(maxRows));
            warnings.add("Results limited to " + maxRows + " rows");
        } else if (!(existing.getRowCount() instanceof LongValue)) {
            throw new IllegalArgumentException("LIMIT must be a positive integer within the configured result cap");
        } else if (((LongValue) existing.getRowCount()).getValue() < 1) {
            throw new IllegalArgumentException("LIMIT must be positive");
        }
    }

    private static class ColumnCollectingVisitor extends ExpressionVisitorAdapter {
        private final List<Column> columns;

        ColumnCollectingVisitor(List<Column> columns) {
            this.columns = columns;
        }

        @Override
        public void visit(net.sf.jsqlparser.expression.Function function) {
            var parameters = function.getParameters();
            if ("count".equalsIgnoreCase(function.getName()) && parameters != null
                    && parameters.getExpressions() != null && parameters.getExpressions().size() > 1) {
                throw new IllegalArgumentException("PostgreSQL COUNT accepts one expression. "
                        + "Use COUNT(DISTINCT (col1, col2)) for a composite identity "
                        + "or count a SELECT DISTINCT subquery.");
            }
            super.visit(function);
        }

        @Override
        public void visit(Column column) {
            columns.add(column);
        }

        @Override
        public void visit(net.sf.jsqlparser.expression.AnalyticExpression expr) {
            if (expr.getExpression() != null) {
                expr.getExpression().accept(this);
            }
            if (expr.getDefaultValue() != null) {
                expr.getDefaultValue().accept(this);
            }
            if (expr.getOffset() != null) {
                expr.getOffset().accept(this);
            }
            if (expr.getFilterExpression() != null) {
                expr.getFilterExpression().accept(this);
            }
            if (expr.getPartitionExpressionList() != null && expr.getPartitionExpressionList().getExpressions() != null) {
                for (var e : expr.getPartitionExpressionList().getExpressions()) {
                    e.accept(this);
                }
            }
            if (expr.getOrderByElements() != null) {
                for (var orderBy : expr.getOrderByElements()) {
                    if (orderBy.getExpression() != null) {
                        orderBy.getExpression().accept(this);
                    }
                }
            }
        }

    }
}
