package com.aide.ingestion.controller;

import com.aide.ingestion.dto.DataUploadJobDto;
import com.aide.ingestion.service.DataUploadService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/job/uploads")
@RequiredArgsConstructor
@Slf4j
public class DataUploadController {

    private final DataUploadService dataUploadService;

    /** Lists all data upload jobs. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<DataUploadJobDto>> listUploads() {
        return ResponseEntity.ok(dataUploadService.getAllJobs());
    }

    /** Streams live progress for a single upload job via SSE. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(value = "/{jobId}/progress/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamJobProgress(@PathVariable UUID jobId) {
        return dataUploadService.openProgressStream(jobId)
                .map(emitter -> ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).body(emitter))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Pauses a running or queued upload job. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/pause")
    public ResponseEntity<?> pauseJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        return dataUploadService.pauseJob(jobId, requestedBy)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Resumes a paused upload job. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/resume")
    public ResponseEntity<?> resumeJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        return dataUploadService.resumeJob(jobId, requestedBy)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Cancels an upload job. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/cancel")
    public ResponseEntity<?> cancelJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        return dataUploadService.cancelJob(jobId, requestedBy)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Deletes a processed/cancelled upload by soft-deleting downstream records. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/delete")
    public ResponseEntity<?> deleteJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        return dataUploadService.deleteCompletedJob(jobId, requestedBy)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Activates a non-deleted upload job for downstream queries/charts. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/activate")
    public ResponseEntity<?> activateJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        try {
            return dataUploadService.toggleJobActivation(jobId, true, requestedBy)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** Deactivates a non-deleted upload job for downstream queries/charts. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{jobId}/deactivate")
    public ResponseEntity<?> deactivateJob(@PathVariable UUID jobId, HttpServletRequest request) {
        String requestedBy = resolveRequestUser(request);
        try {
            return dataUploadService.toggleJobActivation(jobId, false, requestedBy)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private String resolveRequestUser(HttpServletRequest request) {
        String user = request.getHeader("X-User-Email");
        if (user == null || user.isBlank()) {
            user = request.getHeader("X-User-ID");
        }
        if (user == null || user.isBlank()) {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
                user = auth.getName();
            }
        }
        if (user == null || user.isBlank()) {
            throw new org.springframework.security.access.AccessDeniedException("Missing authenticated user context");
        }
        return user;
    }
}

