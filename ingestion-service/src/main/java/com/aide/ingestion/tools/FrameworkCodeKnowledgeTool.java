package com.aide.ingestion.tools;

import com.aide.ingestion.service.IngestionPrompts;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Indexes Java helper signatures and documentation for mapping prompts. */
@Component
@Slf4j
public class FrameworkCodeKnowledgeTool {

    private final Map<String, MethodDocumentation> methods = new LinkedHashMap<>();
    private final Map<String, String> validationRules = new HashMap<>();
    private final Map<String, String> enrichmentCapabilities = new HashMap<>();

    @Data
    @Builder
    public static class MethodDocumentation {
        private String name;
        private String returnType;
        private String signature;
        private String javaDoc;
        private String fullSource;
    }

    public FrameworkCodeKnowledgeTool() {
        loadFrameworkSourceCode();
        validationRules.put("SURVEILLANCE", IngestionPrompts.FRAMEWORK_VALIDATION_SURVEILLANCE);
        validationRules.put("CLINICAL", IngestionPrompts.FRAMEWORK_VALIDATION_CLINICAL);
        enrichmentCapabilities.put(
                "SURVEILLANCE", IngestionPrompts.FRAMEWORK_ENRICHMENT_SURVEILLANCE);
        enrichmentCapabilities.put("CLINICAL", IngestionPrompts.FRAMEWORK_ENRICHMENT_CLINICAL);
    }

    private void loadFrameworkSourceCode() {
        String sourceContent = readBaseDataTransformerSource();
        if (sourceContent != null && !sourceContent.isBlank()) {
            parseMethodsFromSource(sourceContent);
            log.info(
                    "Indexed {} framework helper methods directly from BaseDataTransformer source",
                    methods.size());
        } else {
            log.warn("Could not load helper source; using reflected runtime signatures");
            initFallbackKnowledge();
        }
    }

    private String readBaseDataTransformerSource() {
        // 1. Try classpath resource (packaged via Maven targetPath framework)
        try (InputStream is =
                getClass().getResourceAsStream("/framework/BaseDataTransformer.java")) {
            if (is != null) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception ex) {
            log.debug(
                    "Classpath lookup /framework/BaseDataTransformer.java failed: {}",
                    ex.getMessage());
        }

        // 2. Try filesystem locations for development and tests
        String[] candidatePaths = {
            "ingestion-service/src/main/java/com/aide/ingestion/transform/BaseDataTransformer.java",
            "src/main/java/com/aide/ingestion/transform/BaseDataTransformer.java",
            "/app/src/main/java/com/aide/ingestion/transform/BaseDataTransformer.java"
        };
        for (String path : candidatePaths) {
            File f = new File(path);
            if (f.exists() && f.isFile()) {
                try {
                    return Files.readString(f.toPath(), StandardCharsets.UTF_8);
                } catch (Exception ex) {
                    log.debug("Reading source file {} failed: {}", path, ex.getMessage());
                }
            }
        }
        return null;
    }

    private void parseMethodsFromSource(String source) {
        // Match JavaDoc blocks preceding public methods:
        // (?:/\*\*([\s\S]*?)\*/\s*)?public\s+([A-Za-z0-9_<>,\s?]+)\s+([A-Za-z0-9_]+)\s*\(([^)]*)\)\s*\{
        Pattern methodPattern =
                Pattern.compile(
                        "(?:/\\*\\*([\\s\\S]*?)\\*/\\s*)?public\\s+([A-Za-z0-9_<>,\\[\\]\\s?]+?)\\s+([A-Za-z0-9_]+)\\s*\\(([^)]*)\\)\\s*\\{");
        Matcher matcher = methodPattern.matcher(source);

        while (matcher.find()) {
            String rawDoc = matcher.group(1);
            String returnType = matcher.group(2).trim();
            String methodName = matcher.group(3).trim();
            String params = matcher.group(4).trim();
            int methodStart = matcher.start();
            int bodyStart = matcher.end() - 1; // position of opening brace '{'

            if ("transform".equals(methodName) || "propertyMissing".equals(methodName)) {
                continue;
            }

            // Extract method body by matching balanced braces
            int braceCount = 0;
            int bodyEnd = -1;
            for (int i = bodyStart; i < source.length(); i++) {
                char c = source.charAt(i);
                if (c == '{') braceCount++;
                else if (c == '}') {
                    braceCount--;
                    if (braceCount == 0) {
                        bodyEnd = i + 1;
                        break;
                    }
                }
            }

            String fullSource = "";
            if (bodyEnd > bodyStart) {
                fullSource = source.substring(methodStart, bodyEnd).trim();
            }

            String cleanDoc = cleanJavaDoc(rawDoc);
            String signature = "public " + returnType + " " + methodName + "(" + params + ")";

            // If method is overloaded, record with unique key or append
            MethodDocumentation doc =
                    MethodDocumentation.builder()
                            .name(methodName)
                            .returnType(returnType)
                            .signature(signature)
                            .javaDoc(cleanDoc)
                            .fullSource(fullSource)
                            .build();

            methods.put(signature, doc);
        }
    }

    private String cleanJavaDoc(String rawDoc) {
        if (rawDoc == null || rawDoc.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : rawDoc.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("*")) trimmed = trimmed.substring(1).trim();
            if (!trimmed.isBlank() && !trimmed.startsWith("@")) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append(trimmed);
            }
        }
        return sb.toString();
    }

    private void initFallbackKnowledge() {
        for (var method : com.aide.ingestion.transform.BaseDataTransformer.class.getMethods()) {
            if (!method.getDeclaringClass().getPackageName().equals("com.aide.ingestion.transform")
                    || method.getName().equals("transform")
                    || method.getName().equals("propertyMissing")) continue;
            String signature = method.toGenericString();
            methods.put(
                    signature,
                    MethodDocumentation.builder()
                            .name(method.getName())
                            .signature(signature)
                            .returnType(method.getReturnType().getTypeName())
                            .javaDoc("")
                            .fullSource("")
                            .build());
        }
    }

    /** Returns the actual live Java source code of a framework method. */
    public String lookupHelperCode(String methodName) {
        String code =
                methods.values().stream()
                        .filter(doc -> doc.getName().equals(methodName))
                        .map(
                                doc ->
                                        doc.getFullSource() == null || doc.getFullSource().isBlank()
                                                ? doc.getSignature()
                                                : doc.getFullSource())
                        .collect(java.util.stream.Collectors.joining("\n\n"));
        return code.isBlank() ? "// Unknown framework helper: " + methodName : code;
    }

    /** Returns the JavaDoc explanation of a framework method. */
    public String lookupHelperDoc(String methodName) {
        return methods.values().stream()
                .filter(doc -> doc.getName().equals(methodName))
                .map(doc -> doc.getSignature() + " " + Objects.toString(doc.getJavaDoc(), ""))
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    /**
     * Returns clean, concise comments summarizing all available inherited helper APIs. Simple
     * comments explaining purpose without hardcoding prescriptive templates.
     */
    public String getAvailableHelpersOverview() {
        StringBuilder sb = new StringBuilder();
        sb.append(
                "// INHERITED HELPER API (BaseDataTransformer - use directly without"
                    + " re-implementing):\n");
        for (MethodDocumentation doc : methods.values()) {
            if (doc.getName().equals("resolvePathogen")) continue;
            sb.append("// - ").append(doc.getName()).append(": ");
            sb.append(doc.getSignature());
            if (doc.getJavaDoc() != null && !doc.getJavaDoc().isBlank())
                sb.append(" — ").append(doc.getJavaDoc());
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * Dynamically selects relevant helper source code based on dataset analysis to provide targeted
     * context without bloating the prompt.
     */
    public String getTargetedHelperCode(ColumnSemanticAnalyzerTool.ColumnSemanticsReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append(getAvailableHelpersOverview()).append("\n\n");
        sb.append("// TARGETED INHERITED HELPER CONTRACTS:\n");

        if (report != null && report.isWideAstMatrix()) {
            sb.append(lookupHelperDoc("unpivotAntibiotics")).append("\n\n");
        }
        if (report != null
                && (!report.getDateColumns().isEmpty()
                        || !report.getCandidateYearColumns().isEmpty())) {
            sb.append(lookupHelperDoc("extractYear")).append("\n\n");
        }
        if (report != null && "CLINICAL".equalsIgnoreCase(report.getDomain())) {
            sb.append(lookupHelperDoc("findVal")).append("\n\n");
            sb.append(lookupHelperDoc("decodeWard")).append("\n\n");
            sb.append(lookupHelperDoc("decodeOneHotFlags")).append("\n\n");
        }
        if (report != null && report.getDomain() != null) {
            sb.append(lookupEnrichmentRules(report.getDomain())).append("\n");
        }

        return sb.toString().trim();
    }

    /**
     * Inspects an error diagnostic or trace and returns relevant framework code to guide
     * self-repair during the retry loop.
     */
    public String getRelevantMethodCodeForError(String errorDiagnostic) {
        if (errorDiagnostic == null || errorDiagnostic.isBlank()) {
            return "";
        }
        String lower = errorDiagnostic.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();

        for (Map.Entry<String, MethodDocumentation> entry : methods.entrySet()) {
            String name = entry.getValue().getName().toLowerCase(Locale.ROOT);
            if (lower.contains(name)
                    || (name.equals("extractyear")
                            && (lower.contains("year") || lower.contains("date")))) {
                sb.append("// Framework implementation for '")
                        .append(entry.getKey())
                        .append("':\n");
                sb.append(entry.getValue().getSignature())
                        .append(" ")
                        .append(Objects.toString(entry.getValue().getJavaDoc(), ""))
                        .append("\n\n");
            }
        }
        return sb.toString().trim();
    }

    public String lookupValidationRules(String domain) {
        return validationRules.getOrDefault(
                domain.toUpperCase(Locale.ROOT), "// Standard validation contract for " + domain);
    }

    public String lookupEnrichmentRules(String domain) {
        return enrichmentCapabilities.getOrDefault(
                domain.toUpperCase(Locale.ROOT), "// Standard enrichment for " + domain);
    }
}
