package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for Year table.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "year_lookup")
public class YearLookup {

    @Id
    private Integer year;
}
