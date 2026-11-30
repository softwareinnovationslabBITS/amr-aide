package com.aide.ingestion.service;

import com.aide.ingestion.transform.DataTransformer;

import groovy.lang.GroovyClassLoader;

import jakarta.annotation.PostConstruct;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class GroovySandboxRunner {

    @Value("${ingestion.groovy.max-workers:2}")
    private int maxWorkers = 2;

    @Value("${ingestion.groovy.worker-acquire-timeout-ms:30000}")
    private long workerAcquireTimeoutMillis = 30_000L;

    @Value("${ingestion.groovy.worker-timeout-ms:5000}")
    private long workerTimeoutMillis = 5_000L;

    @Value("${ingestion.groovy.execution-mode:isolated}")
    private String executionMode = "isolated";

    private volatile Semaphore workerPermits = new Semaphore(2, true);

    @PostConstruct
    void initializeWorkerPermits() {
        if (maxWorkers < 1)
            throw new IllegalArgumentException("ingestion.groovy.max-workers must be positive");
        if (workerAcquireTimeoutMillis < 1 || workerTimeoutMillis < 1) {
            throw new IllegalArgumentException("Groovy worker timeouts must be positive");
        }
        workerPermits = new Semaphore(maxWorkers, true);
    }

    public DataTransformer compileAuto(String groovyCode) throws Exception {
        if ("isolated".equalsIgnoreCase(executionMode)) {
            return compileIsolated(groovyCode);
        }
        if ("in_process".equalsIgnoreCase(executionMode)) return compile(groovyCode);
        throw new IllegalArgumentException("Unknown Groovy execution mode: " + executionMode);
    }

    public DataTransformer compileIsolated(String groovyCode) throws Exception {
        if (groovyCode == null || groovyCode.isBlank())
            throw new IllegalArgumentException("Script is empty");
        Semaphore permits = workerPermits;
        if (!permits.tryAcquire(workerAcquireTimeoutMillis, TimeUnit.MILLISECONDS)) {
            throw new IllegalStateException(
                    "Groovy worker capacity is full; retry after an active transformation"
                            + " completes");
        }
        boolean transferred = false;
        try {
            DataTransformer worker =
                    new GroovyWorkerTransformer(
                            normalizeGroovyCode(groovyCode), workerTimeoutMillis, permits::release);
            transferred = true;
            return worker;
        } finally {
            if (!transferred) permits.release();
        }
    }

    public DataTransformer compile(String groovyCode) throws Exception {
        if (groovyCode == null || groovyCode.isBlank()) {
            throw new IllegalArgumentException("Groovy code is empty");
        }

        // Security Pre-check: Reject dangerous execution patterns immediately
        if (groovyCode.contains(".execute(")
                || groovyCode.contains(".execute()")
                || groovyCode.contains("Runtime.getRuntime()")
                || groovyCode.contains("ProcessBuilder")
                || groovyCode.contains("System.exit")
                || groovyCode.contains("GroovyShell")
                || groovyCode.contains("@Grab")
                || groovyCode.contains("ExpandoMetaClass")
                || groovyCode.contains("getClassLoader")
                || groovyCode.contains(".setAccessible(")) {
            throw new SecurityException(
                    "Script contains disallowed system, reflection, or process execution methods");
        }

        String normalizedCode = normalizeGroovyCode(groovyCode);

        org.codehaus.groovy.control.CompilerConfiguration config =
                new org.codehaus.groovy.control.CompilerConfiguration();
        config.setScriptBaseClass("com.aide.ingestion.transform.BaseScriptTransformer");

        org.codehaus.groovy.control.customizers.SecureASTCustomizer secureAST =
                new org.codehaus.groovy.control.customizers.SecureASTCustomizer();
        secureAST.setPackageAllowed(false);
        secureAST.setIndirectImportCheckEnabled(true);
        secureAST.setStarImportsBlacklist(
                List.of(
                        "java.lang.reflect",
                        "java.io",
                        "java.net",
                        "java.nio",
                        "java.sql",
                        "javax.sql",
                        "groovy.sql",
                        "groovy.lang.GroovyShell",
                        "groovy.lang.GroovyClassLoader"));
        secureAST.setImportsBlacklist(
                List.of(
                        "java.lang.System",
                        "java.lang.Runtime",
                        "java.lang.Process",
                        "java.lang.ProcessBuilder",
                        "java.lang.Thread",
                        "java.lang.ClassLoader",
                        "java.lang.reflect.Method",
                        "java.lang.reflect.Field",
                        "java.lang.reflect.Constructor",
                        "java.io.File",
                        "java.io.FileInputStream",
                        "java.io.FileOutputStream",
                        "java.net.Socket",
                        "java.net.URL",
                        "java.net.HttpURLConnection",
                        "groovy.sql.Sql"));
        secureAST.setReceiversClassesBlackList(
                List.of(
                        System.class,
                        Runtime.class,
                        Process.class,
                        ProcessBuilder.class,
                        Thread.class,
                        ClassLoader.class,
                        Class.class,
                        java.io.File.class,
                        java.lang.reflect.Method.class,
                        java.lang.reflect.Field.class,
                        java.lang.reflect.Constructor.class));

        org.codehaus.groovy.control.customizers.ImportCustomizer importCustomizer =
                new org.codehaus.groovy.control.customizers.ImportCustomizer();
        importCustomizer.addStarImports(
                "com.aide.ingestion.dto",
                "com.aide.ingestion.transform",
                "java.util",
                "java.time",
                "java.util.regex");
        importCustomizer.addImport("TaxonomyDrug", "com.aide.ingestion.dto.TaxonomyDrug");
        importCustomizer.addImport("TaxonomyPathogen", "com.aide.ingestion.dto.TaxonomyPathogen");
        importCustomizer.addImport("TaxonomyDrugDto", "com.aide.ingestion.dto.TaxonomyDrugDto");
        importCustomizer.addImport(
                "TaxonomyPathogenDto", "com.aide.ingestion.dto.TaxonomyPathogenDto");
        importCustomizer.addImport("TaxonomyGeneDto", "com.aide.ingestion.dto.TaxonomyGeneDto");
        importCustomizer.addImport(
                "BaseDataTransformer", "com.aide.ingestion.transform.BaseDataTransformer");

        config.addCompilationCustomizers(secureAST, importCustomizer);

        GroovyClassLoader loader =
                new GroovyClassLoader(Thread.currentThread().getContextClassLoader(), config);
        Class<?> parsedClass;
        try {
            parsedClass = loader.parseClass(normalizedCode);
        } catch (org.codehaus.groovy.control.MultipleCompilationErrorsException mce) {
            if (mce.getMessage().contains("Can't have an abstract method")
                    && normalizedCode.contains("implements")) {
                log.warn(
                        "Stripping 'implements' clause to allow duck-typing execution: {}",
                        mce.getMessage());
                String duckCode =
                        normalizedCode.replaceAll(
                                "implements\\s+([a-zA-Z0-9_.]+\\.)?DataTransformer", "");
                parsedClass = loader.parseClass(duckCode);
            } else {
                try {
                    loader.close();
                } catch (Exception ignored) {
                }
                throw mce;
            }
        }

        if (DataTransformer.class.isAssignableFrom(parsedClass)) {
            DataTransformer instance =
                    (DataTransformer) parsedClass.getDeclaredConstructor().newInstance();
            return new DataTransformer() {
                @Override
                public List<Map<String, Object>> transform(
                        Map<String, Object> record, Map<String, Object> referenceMaps) {
                    return instance.transform(record, referenceMaps);
                }

                @Override
                public Map<String, Object> sanitizeRow(Map<String, Object> map) {
                    return instance.sanitizeRow(map);
                }

                @Override
                public List<Map<String, Object>> extractGenes(
                        Map<String, Object> record, Object geneReferenceObj) {
                    return instance.extractGenes(record, geneReferenceObj);
                }

                @Override
                public void close() throws Exception {
                    try {
                        instance.close();
                    } finally {
                        loader.close();
                    }
                }
            };
        }

        // Dynamic duck-typing adapter: invokes "transform" dynamically
        Object instance = parsedClass.getDeclaredConstructor().newInstance();
        groovy.lang.MetaClass metaClass =
                groovy.lang.GroovySystem.getMetaClassRegistry().getMetaClass(instance.getClass());
        return new DataTransformer() {
            @Override
            @SuppressWarnings("unchecked")
            public List<Map<String, Object>> transform(
                    Map<String, Object> record, Map<String, Object> referenceMaps) {
                try {
                    Object res;
                    try {
                        res =
                                metaClass.invokeMethod(
                                        instance,
                                        "transform",
                                        new Object[] {record, referenceMaps});
                    } catch (groovy.lang.MissingMethodException mme) {
                        res = metaClass.invokeMethod(instance, "transform", new Object[] {record});
                    }

                    if (res == null) return Collections.emptyList();
                    if (res instanceof List) return (List<Map<String, Object>>) res;
                    if (res instanceof Map) return List.of((Map<String, Object>) res);
                    return Collections.emptyList();
                } catch (Exception e) {
                    throw new RuntimeException(
                            "Runtime error in dynamic transform method: " + e.getMessage(), e);
                }
            }

            @Override
            public void close() throws Exception {
                try {
                    if (instance instanceof AutoCloseable ac) ac.close();
                } finally {
                    loader.close();
                }
            }
        };
    }

    public List<Map<String, Object>> executePreview(
            String groovyCode,
            List<Map<String, Object>> sampleRows,
            Map<String, Object> referenceMaps)
            throws Exception {

        DataTransformer transformer = compileAuto(groovyCode);
        java.util.concurrent.ExecutorService executor =
                java.util.concurrent.Executors.newSingleThreadExecutor();
        java.util.concurrent.Future<List<Map<String, Object>>> future =
                executor.submit(
                        () -> {
                            List<Map<String, Object>> preview = new ArrayList<>();
                            Exception firstEx = null;
                            for (Map<String, Object> row : sampleRows) {
                                if (preview.size() >= 1000) break;
                                try {
                                    List<Map<String, Object>> canonicalRows =
                                            transformer.transform(row, referenceMaps);
                                    if (canonicalRows != null && !canonicalRows.isEmpty()) {
                                        for (Map<String, Object> cr : canonicalRows) {
                                            if (preview.size() >= 1000) break;
                                            preview.add(transformer.sanitizeRow(cr));
                                        }
                                    }
                                } catch (Exception ex) {
                                    if (firstEx == null) firstEx = ex;
                                    log.debug(
                                            "Row transformation preview error: {}",
                                            ex.getMessage());
                                }
                            }

                            if (preview.isEmpty() && !sampleRows.isEmpty()) {
                                if (firstEx != null) {
                                    throw new IllegalStateException(
                                            "Transformer runtime error on sample row: "
                                                    + firstEx.getMessage(),
                                            firstEx);
                                } else {
                                    throw new IllegalStateException(
                                            "Transformer executed but produced 0 canonical preview"
                                                    + " rows from "
                                                    + sampleRows.size()
                                                    + " sample rows. Check field mapping keys.");
                                }
                            }

                            return preview;
                        });

        try {
            return future.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException te) {
            future.cancel(true);
            throw new SecurityException(
                    "Script execution timed out (5 seconds limit exceeded)", te);
        } catch (java.util.concurrent.ExecutionException ee) {
            Throwable cause = ee.getCause();
            if (cause instanceof Exception ex) throw ex;
            throw new RuntimeException("Script execution failed: " + cause.getMessage(), cause);
        } finally {
            executor.shutdownNow();
            transformer.close();
        }
    }

    public String normalizeGroovyCode(String code) {
        if (code == null || code.isBlank()) return "";
        String clean = GroovyScriptNormalizer.normalizeScript(code.trim());

        // Strip package declarations to satisfy SecureASTCustomizer package-free sandbox
        // requirement
        clean = clean.replaceAll("(?m)^\\s*package\\s+[^;\\n]+;?\\s*$", "").trim();

        // 1. Check if there is a class definition
        int classIdx = clean.indexOf("class ");
        if (classIdx != -1) {
            String beforeClass = clean.substring(0, classIdx);
            String fromClass = clean.substring(classIdx);

            StringBuilder header = new StringBuilder();
            StringBuilder methodsBefore = new StringBuilder();

            for (String line : beforeClass.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (trimmed.startsWith("package ")) {
                    continue;
                }
                if (trimmed.startsWith("import ")) {
                    header.append(line).append("\n");
                } else if (!trimmed.isEmpty()) {
                    methodsBefore.append(line).append("\n");
                }
            }

            int lastBrace = fromClass.lastIndexOf('}');
            if (lastBrace != -1) {
                String insideClass = fromClass.substring(0, lastBrace);
                String afterClass = fromClass.substring(lastBrace + 1).trim();

                fromClass =
                        insideClass
                                + "\n\n"
                                + (methodsBefore.isEmpty()
                                        ? ""
                                        : "// Methods moved from before class:\n"
                                                + methodsBefore
                                                + "\n")
                                + (afterClass.isEmpty()
                                        ? ""
                                        : "// Methods moved from after class:\n"
                                                + afterClass
                                                + "\n")
                                + "}\n";
            }

            clean = header.toString() + "\n" + fromClass;

            // 2. Ensure class extends BaseDataTransformer
            if (clean.matches("(?s).*class\\s+[A-Za-z0-9_]+\\s+implements\\s+.*")) {
                clean =
                        clean.replaceAll(
                                "class\\s+([A-Za-z0-9_]+)\\s+implements\\s+([a-zA-Z0-9_.]+\\.)?DataTransformer",
                                "class $1 extends"
                                        + " com.aide.ingestion.transform.BaseDataTransformer");
            } else if (!clean.matches(
                    "(?s).*class\\s+[A-Za-z0-9_]+\\s+(extends|implements)\\b.*")) {
                clean =
                        clean.replaceFirst(
                                "class\\s+([A-Za-z0-9_]+)\\s*\\{",
                                "class $1 extends com.aide.ingestion.transform.BaseDataTransformer"
                                        + " {");
            }
        }
        return clean;
    }
}
