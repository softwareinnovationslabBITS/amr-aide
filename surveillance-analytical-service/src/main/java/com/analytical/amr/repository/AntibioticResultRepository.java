package com.analytical.amr.repository;

import com.analytical.amr.entity.AntibioticResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for Antibiotic Result resistance queries.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Repository
public interface AntibioticResultRepository extends JpaRepository<AntibioticResult, Long> {

    /** Queries aggregated resistance percentages grouped by country. */
    @Query(value = """
        SELECT
            m.country_code AS countryCode,
            m.country_name AS countryName,
            NULL AS antibiotic,
            NULL AS pathogen,
            NULL AS year,
            CASE
                WHEN SUM(m.total_pairs) = 0 THEN NULL
                WHEN :interpretation = 'RESISTANT' THEN 100.0 * SUM(m.resistant_count) / SUM(m.total_pairs)
                WHEN :interpretation = 'SUSCEPTIBLE' THEN 100.0 * SUM(m.susceptible_count) / SUM(m.total_pairs)
                ELSE 100.0 * SUM(m.intermediate_count) / SUM(m.total_pairs)
            END AS resistancePercentage,
            SUM(m.total_pairs) AS totalPairs,
            SUM(m.resistant_count) AS resistantCount,
            SUM(m.intermediate_count) AS intermediateCount,
            SUM(m.susceptible_count) AS susceptibleCount
        FROM mv_country_resistance_dim m
        WHERE
            (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:years, 1), 0) = 0 OR m.year = ANY(:years))
        GROUP BY
            m.country_code, m.country_name
        ORDER BY
            m.country_code
    """, nativeQuery = true)
    List<Object[]> findCountryResistance(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("years") Integer[] years,
            @Param("interpretation") String interpretation);

    /** Queries country-level resistance percentages from pre-aggregated materialized view. */
    @Query(value = """
        SELECT
            m.country_code AS countryCode,
            m.country_name AS countryName,
            NULL AS antibiotic,
            NULL AS pathogen,
            NULL AS year,
            CASE
                WHEN m.total_pairs = 0 THEN NULL
                WHEN :interpretation = 'RESISTANT' THEN 100.0 * m.resistant_count / m.total_pairs
                WHEN :interpretation = 'SUSCEPTIBLE' THEN 100.0 * m.susceptible_count / m.total_pairs
                ELSE 100.0 * m.intermediate_count / m.total_pairs
            END AS resistancePercentage,
            m.total_pairs AS totalPairs,
            m.resistant_count AS resistantCount,
            m.intermediate_count AS intermediateCount,
            m.susceptible_count AS susceptibleCount
        FROM mv_country_resistance_summary m
        ORDER BY m.country_code
    """, nativeQuery = true)
    List<Object[]> findCountryResistanceCached(@Param("interpretation") String interpretation);

    /** Queries aggregated resistance percentages grouped by state. */
    @Query(value = """
        SELECT
            m.state_code AS stateCode,
            m.state_name AS stateName,
            NULL AS antibiotic,
            NULL AS pathogen,
            NULL AS year,
            CASE
                WHEN SUM(m.total_pairs) = 0 THEN NULL
                WHEN :interpretation = 'RESISTANT' THEN 100.0 * SUM(m.resistant_count) / SUM(m.total_pairs)
                WHEN :interpretation = 'SUSCEPTIBLE' THEN 100.0 * SUM(m.susceptible_count) / SUM(m.total_pairs)
                ELSE 100.0 * SUM(m.intermediate_count) / SUM(m.total_pairs)
            END AS resistancePercentage,
            SUM(m.total_pairs) AS totalPairs,
            SUM(m.resistant_count) AS resistantCount,
            SUM(m.intermediate_count) AS intermediateCount,
            SUM(m.susceptible_count) AS susceptibleCount
        FROM mv_state_resistance_dim m
        WHERE
            (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:years, 1), 0) = 0 OR m.year = ANY(:years))
            AND m.country_iso3 = 'USA'
        GROUP BY
            m.state_code, m.state_name
        ORDER BY
            m.state_code
    """, nativeQuery = true)
    List<Object[]> findStateResistance(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("years") Integer[] years,
            @Param("interpretation") String interpretation);

    /** Queries state-level resistance percentages from pre-aggregated materialized view. */
    @Query(value = """
        SELECT
            m.state_code AS stateCode,
            m.state_name AS stateName,
            NULL AS antibiotic,
            NULL AS pathogen,
            NULL AS year,
            CASE
                WHEN m.total_pairs = 0 THEN NULL
                WHEN :interpretation = 'RESISTANT' THEN 100.0 * m.resistant_count / m.total_pairs
                WHEN :interpretation = 'SUSCEPTIBLE' THEN 100.0 * m.susceptible_count / m.total_pairs
                ELSE 100.0 * m.intermediate_count / m.total_pairs
            END AS resistancePercentage,
            m.total_pairs AS totalPairs,
            m.resistant_count AS resistantCount,
            m.intermediate_count AS intermediateCount,
            m.susceptible_count AS susceptibleCount
        FROM mv_state_resistance_summary m
        WHERE m.country_iso3 = 'USA'
        ORDER BY m.state_code
    """, nativeQuery = true)
    List<Object[]> findStateResistanceCached(@Param("interpretation") String interpretation);
}
