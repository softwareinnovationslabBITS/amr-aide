package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for categorical count data (bar/pie charts).
 *
 * @author vishrut.bhushan
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CategoryCountDTO implements Serializable {
    private String category;
    private Long count;
    private Double percentage;
}
