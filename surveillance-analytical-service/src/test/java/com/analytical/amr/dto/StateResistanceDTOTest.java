package com.analytical.amr.dto;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StateResistanceDTOTest {
    @Test
    void cachedStateResultsRoundTripThroughRedisJson() {
        var state = new StateResistanceDTO("CA", "California", null, null, null,
                25.0, 100L, 25L, 5L, 70L);
        var serializer = new GenericJackson2JsonRedisSerializer();
        var restored = (List<?>) serializer.deserialize(serializer.serialize(new ArrayList<>(List.of(state))));

        assertEquals(List.of(state), restored);
    }
}
