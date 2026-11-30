package com.aide.ingestion.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.aide.ingestion.dto.JobProgressMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class JobProgressRedisBridge implements MessageListener {
    private final ObjectMapper objectMapper;
    private final JobProgressSseRegistry registry;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            JobProgressMessage progress = objectMapper.readValue(message.getBody(), JobProgressMessage.class);
            registry.publish(progress);
        } catch (Exception exception) {
            log.warn("Ignoring invalid cross-replica ingestion progress event: {}", exception.getMessage());
        }
    }
}
