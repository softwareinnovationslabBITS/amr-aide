package com.aide.ingestion.sse;

import com.aide.ingestion.dto.JobProgressMessage;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class JobProgressSseRegistry {

    private final Map<String, Set<SseEmitter>> jobSubscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String jobId, JobProgressMessage initialProgress) {
        SseEmitter emitter = new SseEmitter(0L); // No timeout
        jobSubscribers.computeIfAbsent(jobId, ignored -> ConcurrentHashMap.newKeySet()).add(emitter);

        Runnable cleanup = () -> removeEmitter(jobId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError((ex) -> cleanup.run());

        if (initialProgress != null) {
            try {
                sendProgress(emitter, initialProgress);
                if (isTerminalStatus(initialProgress.getStatus())) {
                    cleanup.run();
                    try {
                        emitter.complete();
                    } catch (IllegalStateException ignored) {
                    }
                }
            } catch (IOException ex) {
                cleanup.run();
            }
        }

        return emitter;
    }

    public void publish(JobProgressMessage progress) {
        if (progress == null || progress.getJobId() == null) {
            return;
        }
        Set<SseEmitter> emitters = jobSubscribers.get(progress.getJobId());
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        for (SseEmitter emitter : emitters.toArray(new SseEmitter[0])) {
            try {
                sendProgress(emitter, progress);
                if (isTerminalStatus(progress.getStatus())) {
                    removeEmitter(progress.getJobId(), emitter);
                    try {
                        emitter.complete();
                    } catch (IllegalStateException ignored) {
                    }
                }
            } catch (IOException ex) {
                log.debug("Failed SSE send for job={}: {}", progress.getJobId(), ex.getMessage());
                removeEmitter(progress.getJobId(), emitter);
            }
        }
    }

    private void sendProgress(SseEmitter emitter, JobProgressMessage progress) throws IOException {
        emitter.send(SseEmitter.event()
                .name("progress")
                .data(progress));
    }

    private boolean isTerminalStatus(String status) {
        return "Processed".equalsIgnoreCase(status)
                || "Failed".equalsIgnoreCase(status)
                || "Cancelled".equalsIgnoreCase(status)
                || "Deleted".equalsIgnoreCase(status);
    }

    private void removeEmitter(String jobId, SseEmitter emitter) {
        Set<SseEmitter> emitters = jobSubscribers.get(jobId);
        if (emitters == null) {
            return;
        }
        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            jobSubscribers.remove(jobId);
        }
    }

    @PreDestroy
    public void shutdown() {
        for (Set<SseEmitter> emitters : jobSubscribers.values()) {
            for (SseEmitter emitter : emitters) {
                emitter.complete();
            }
        }
        jobSubscribers.clear();
    }
}

