package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContextInfoDTO {

    private DefaultContext defaultContext;
    private List<ToolCallTrace> toolCalls;
    private int sqlAttempts;
    private boolean guardrailPassed;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DefaultContext {
        private String domain;
        private List<String> tablesLoaded;
        private String groundedDbValues;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolCallTrace {
        private int turn;
        private String toolName;
        private List<String> keywords;
        private java.util.Map<String, Object> arguments;
        private Object observation;
        private int chunksCount;
        private List<ToolChunkSnippet> chunks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolChunkSnippet {
        private String title;
        private String section;
        private Double score;
        private String preview;
    }
}
