package com.analytical.amr.controller;

import com.analytical.amr.dto.QueryExecutionRequest;
import com.analytical.amr.dto.QueryExecutionResponse;
import com.analytical.amr.service.QueryExecutionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import com.analytical.amr.util.SqlErrorFeedback;

/**
 * Executes read-only SQL queries for AMR analytics.
 */
@RestController
@RequestMapping("/api/surveillance/query")
@RequiredArgsConstructor
@Slf4j
public class QueryExecutionController {

    private final QueryExecutionService queryExecutionService;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/execute")
    public ResponseEntity<?> execute(@RequestBody QueryExecutionRequest request) {
        try {
            QueryExecutionResponse response = queryExecutionService.execute(request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException exc) {
            log.warn("Query execution rejected: {}", exc.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", exc.getMessage()));
        } catch (Exception exc) {
            SqlErrorFeedback feedback = SqlErrorFeedback.from(exc);
            if (feedback.queryError()) log.warn("Query execution rejected sqlState={} reason={}", feedback.sqlState(), feedback.error());
            else log.error("Query execution failed sqlState={} exceptionType={}", feedback.sqlState(), exc.getClass().getSimpleName());
            return ResponseEntity.status(feedback.queryError() ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", feedback.error(), "sqlState", feedback.sqlState()));
        }
    }
}
