package com.analytical.amr.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Generic DTO for dropdown options.
 *
 * @param <Key>   The type of key
 * @param <Value> The type of value
 * @author vishrut.bhushan
 * @version 1.1
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DropdownResponse<Key, Value> implements Serializable {
    private Key key;
    private Value value;

    /** Creates a new DropdownResponse from the given key and value. */
    public static <Key, Value> DropdownResponse<Key, Value> of(Key key, Value value) {
        return DropdownResponse.<Key, Value>builder()
                .key(key)
                .value(value)
                .build();
    }
}
