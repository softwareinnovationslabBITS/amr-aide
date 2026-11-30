package com.aide.ingestion.service;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class GroovyScriptNormalizer {
    private GroovyScriptNormalizer() { }

    public static boolean isMapToListContractError(String error) {
        if (error == null) return false;
        String normalized = error.toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("cannot cast object")
                && normalized.contains("java.util.list")
                && normalized.contains("map");
    }

    public static String normalizeScript(String script) {
        if (script == null || script.isBlank()) return script;
        String s = normalizeSingleRecordListReturn(script);
        String result = normalizeElvisReturns(s);
        if (!result.equals(script)) {
            log.info("Normalized Groovy script syntax (rewrote single record returns or elvis return expressions)");
        }
        return result;
    }

    public static String normalizeElvisReturns(String script) {
        if (script == null || script.isBlank()) return script;
        String patternWithVar = "(?m)^(\\s*(?:(?:def|[A-Za-z0-9_<>]+)\\s+)?([a-zA-Z0-9_]+)\\s*=\\s*)(.+?)\\s*\\?:\\s*return\\s*(\\[\\]|null|Collections\\.emptyList\\(\\));?";
        String normalized = script.replaceAll(patternWithVar, "$1$3\nif (!$2) return $4");

        String patternBare = "(?m)^(\\s*)(.+?)\\s*\\?:\\s*return\\s*(\\[\\]|null|Collections\\.emptyList\\(\\));?";
        return normalized.replaceAll(patternBare, "$1if (!$2) return $3");
    }

    public static String normalizeSingleRecordListReturn(String script) {
        if (script == null || script.isBlank()) return script;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?m)^(\\s*return\\s+)(\\[(?!\\[))")
                .matcher(script);
        StringBuilder normalized = new StringBuilder(script.length() + 8);
        int copiedThrough = 0;
        int searchFrom = 0;
        while (matcher.find(searchFrom)) {
            int openingBracket = matcher.start(2);
            int closingBracket = matchingSquareBracket(script, openingBracket);
            if (closingBracket < 0 || !hasTopLevelMapSeparator(script, openingBracket, closingBracket)) {
                searchFrom = matcher.end();
                continue;
            }
            normalized.append(script, copiedThrough, matcher.end(2));
            normalized.append('[');
            normalized.append(script, matcher.end(2), closingBracket + 1);
            normalized.append(']');
            copiedThrough = closingBracket + 1;
            searchFrom = copiedThrough;
        }
        if (normalized.isEmpty()) return script;
        normalized.append(script, copiedThrough, script.length());
        return normalized.toString();
    }

    private static int matchingSquareBracket(String source, int openingBracket) {
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        boolean lineComment = false;
        boolean blockComment = false;
        for (int i = openingBracket; i < source.length(); i++) {
            char current = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (lineComment) {
                if (current == '\n') lineComment = false;
                continue;
            }
            if (blockComment) {
                if (current == '*' && next == '/') { blockComment = false; i++; }
                continue;
            }
            if (quote != 0) {
                if (escaped) escaped = false;
                else if (current == '\\') escaped = true;
                else if (current == quote) quote = 0;
                continue;
            }
            if (current == '/' && next == '/') { lineComment = true; i++; continue; }
            if (current == '/' && next == '*') { blockComment = true; i++; continue; }
            if (current == '\'' || current == '\"') { quote = current; continue; }
            if (current == '[') depth++;
            else if (current == ']' && --depth == 0) return i;
        }
        return -1;
    }

    private static boolean hasTopLevelMapSeparator(String source, int openingBracket, int closingBracket) {
        int squareDepth = 0;
        int braceDepth = 0;
        int parenDepth = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = openingBracket; i <= closingBracket; i++) {
            char current = source.charAt(i);
            if (quote != 0) {
                if (escaped) escaped = false;
                else if (current == '\\') escaped = true;
                else if (current == quote) quote = 0;
                continue;
            }
            if (current == '\'' || current == '\"') { quote = current; continue; }
            if (current == '[') squareDepth++;
            else if (current == ']') squareDepth--;
            else if (current == '{') braceDepth++;
            else if (current == '}') braceDepth--;
            else if (current == '(') parenDepth++;
            else if (current == ')') parenDepth--;
            else if (current == ':' && squareDepth == 1 && braceDepth == 0 && parenDepth == 0) return true;
        }
        return false;
    }
}
