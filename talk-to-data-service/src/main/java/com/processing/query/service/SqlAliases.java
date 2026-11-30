package com.processing.query.service;

import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.PlainSelect;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class SqlAliases {
    private SqlAliases() { }

    static void quote(List<PlainSelect> selects, List<Column> columns) {
        Set<String> aliases = new HashSet<>();
        for (PlainSelect select : selects) {
            quoteAlias(select.getFromItem(), aliases);
            if (select.getJoins() != null) {
                for (var join : select.getJoins()) quoteAlias(join.getRightItem(), aliases);
            }
        }
        for (Column column : columns) {
            if (column.getTable() == null || column.getTable().getName() == null) continue;
            String name = column.getTable().getName();
            if (!name.startsWith("\"") && aliases.contains(name.toLowerCase(Locale.ROOT))) {
                column.getTable().setName(quoted(name));
            }
        }
    }

    private static void quoteAlias(FromItem item, Set<String> aliases) {
        if (item == null || item.getAlias() == null) return;
        String name = item.getAlias().getName();
        if (name == null || name.startsWith("\"")) return;
        aliases.add(name.toLowerCase(Locale.ROOT));
        item.getAlias().setName(quoted(name));
    }

    private static String quoted(String name) {
        return "\"" + name.toLowerCase(Locale.ROOT).replace("\"", "\"\"") + "\"";
    }
}
