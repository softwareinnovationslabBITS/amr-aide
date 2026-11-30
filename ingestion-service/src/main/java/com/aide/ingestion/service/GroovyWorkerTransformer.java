package com.aide.ingestion.service;

import com.aide.ingestion.transform.DataTransformer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Keeps script execution in a separate JVM with bounded heap and a parent-enforced timeout. */
@Slf4j
final class GroovyWorkerTransformer implements DataTransformer {
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Process process;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final ExecutorService readExecutor =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread thread = new Thread(r, "groovy-worker-response");
                        thread.setDaemon(true);
                        return thread;
                    });
    private final long timeoutMillis;
    private final Runnable onClosed;
    private boolean referencesInitialized;
    private final AtomicBoolean permitReleased = new AtomicBoolean();

    GroovyWorkerTransformer(String script, long timeoutMillis, Runnable onClosed) throws Exception {
        this.timeoutMillis = timeoutMillis;
        this.onClosed = onClosed;
        process =
                new ProcessBuilder(command())
                        .redirectError(ProcessBuilder.Redirect.INHERIT)
                        .start();
        reader =
                new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        writer =
                new BufferedWriter(
                        new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        try {
            writer.write(objectMapper.writeValueAsString(Map.of("script", script)));
            writer.newLine();
            writer.flush();
            Map<String, Object> ready = readResponse(30_000);
            if (!Boolean.TRUE.equals(ready.get("ready"))) {
                throw new IllegalStateException(
                        "Groovy worker did not confirm script preparation: " + ready.get("error"));
            }
        } catch (Exception exception) {
            terminateProcess();
            readExecutor.shutdownNow();
            throw exception;
        }
    }

    private List<String> command() {
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        String[] classpathEntries =
                classpath.split(
                        java.util.regex.Pattern.quote(System.getProperty("path.separator")));
        boolean executableBootJar =
                java.util.Arrays.stream(classpathEntries)
                        .anyMatch(entry -> entry.endsWith(".jar") && entry.contains("app"));
        java.util.ArrayList<String> command =
                new java.util.ArrayList<>(
                        List.of(
                                javaExecutable,
                                "-Xms32m",
                                "-Xmx192m",
                                "-XX:MaxMetaspaceSize=96m",
                                "-XX:MaxDirectMemorySize=16m",
                                "-XX:ActiveProcessorCount=1",
                                "-XX:+UseSerialGC",
                                "-cp",
                                classpath));
        if (executableBootJar) {
            command.add(1, "-Dloader.main=com.aide.ingestion.service.GroovyWorkerMain");
            command.add("org.springframework.boot.loader.launch.PropertiesLauncher");
        } else {
            command.add("com.aide.ingestion.service.GroovyWorkerMain");
        }
        return command;
    }

    @Override
    public synchronized List<Map<String, Object>> transform(
            Map<String, Object> record, Map<String, Object> referenceMaps) {
        if (!process.isAlive())
            throw new IllegalStateException("Groovy worker exited before transformation");
        try {
            if (!referencesInitialized) {
                writer.write(
                        objectMapper.writeValueAsString(Map.of("referenceMaps", referenceMaps)));
                writer.newLine();
                writer.flush();
                var initialized = readResponse(timeoutMillis);
                if (!Boolean.TRUE.equals(initialized.get("referencesReady")))
                    throw new IllegalStateException(
                            "Groovy worker could not initialize reference dictionaries");
                referencesInitialized = true;
            }
            writer.write(objectMapper.writeValueAsString(Map.of("record", record)));
            writer.newLine();
            writer.flush();
            Map<String, Object> response = readResponse(timeoutMillis);
            Object error = response.get("error");
            if (error != null) throw new WorkerScriptException(error.toString());
            Object rows = response.get("rows");
            if (rows == null) return List.of();
            return objectMapper.convertValue(
                    rows, new TypeReference<List<Map<String, Object>>>() {});
        } catch (TimeoutException timeout) {
            destroyWorker();
            throw new IllegalStateException(
                    "Groovy worker exceeded the " + timeoutMillis + " ms per-record time limit",
                    timeout);
        } catch (WorkerScriptException scriptException) {
            throw scriptException;
        } catch (Exception exception) {
            destroyWorker();
            if (exception instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IllegalStateException("Groovy worker communication failed", exception);
        }
    }

    private Map<String, Object> readResponse(long timeout) throws Exception {
        Future<String> result = readExecutor.submit(reader::readLine);
        String line;
        try {
            line = result.get(timeout, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.ExecutionException executionException) {
            throw new IllegalStateException(
                    "Could not read Groovy worker response", executionException.getCause());
        }
        if (line == null)
            throw new IllegalStateException("Groovy worker closed its response stream");
        return objectMapper.readValue(line, MAP_TYPE);
    }

    private static final class WorkerScriptException extends RuntimeException {
        private WorkerScriptException(String message) {
            super(message);
        }
    }

    private void terminateProcess() {
        process.destroy();
        try {
            if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    private void releasePermit() {
        if (permitReleased.compareAndSet(false, true)) onClosed.run();
    }

    private void destroyWorker() {
        terminateProcess();
        readExecutor.shutdownNow();
        releasePermit();
    }

    @Override
    public void close() {
        if (process.isAlive()) {
            try {
                writer.close();
            } catch (Exception ignored) {
            }
            destroyWorker();
        } else {
            readExecutor.shutdownNow();
            releasePermit();
        }
    }
}
