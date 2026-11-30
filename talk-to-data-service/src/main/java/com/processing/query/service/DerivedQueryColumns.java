package com.processing.query.service;

import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectBody;
import net.sf.jsqlparser.statement.select.SelectExpressionItem;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.SubSelect;
import net.sf.jsqlparser.statement.select.WithItem;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class DerivedQueryColumns {
    private DerivedQueryColumns() { }

    static void add(Select select, List<PlainSelect> selects,
            Map<String, Set<String>> columnsByTable) {
        if (select.getWithItemsList() != null) {
            for (WithItem item : select.getWithItemsList()) {
                if (item.getSubSelect() != null) {
                    columnsByTable.put(item.getName().toLowerCase(Locale.ROOT),
                            projectedColumns(item.getSubSelect().getSelectBody()));
                }
            }
        }
        for (PlainSelect plain : selects) {
            addSubqueryColumns(plain.getFromItem(), columnsByTable);
            if (plain.getJoins() != null) {
                for (Join join : plain.getJoins()) addSubqueryColumns(join.getRightItem(), columnsByTable);
            }
        }
    }

    private static void addSubqueryColumns(Object from, Map<String, Set<String>> columnsByTable) {
        if (from instanceof SubSelect subquery && subquery.getAlias() != null) {
            columnsByTable.put(subquery.getAlias().getName().toLowerCase(Locale.ROOT),
                    projectedColumns(subquery.getSelectBody()));
        }
    }

    private static Set<String> projectedColumns(SelectBody body) {
        if (body instanceof SetOperationList union) return projectedColumns(union.getSelects().get(0));
        Set<String> names = new HashSet<>();
        if (body instanceof PlainSelect plain && plain.getSelectItems() != null) {
            for (SelectItem item : plain.getSelectItems()) {
                if (item instanceof SelectExpressionItem expression) {
                    if (expression.getAlias() != null) names.add(expression.getAlias().getName().toLowerCase(Locale.ROOT));
                    else if (expression.getExpression() instanceof Column column) names.add(column.getColumnName().toLowerCase(Locale.ROOT));
                }
            }
        }
        return names;
    }

}
