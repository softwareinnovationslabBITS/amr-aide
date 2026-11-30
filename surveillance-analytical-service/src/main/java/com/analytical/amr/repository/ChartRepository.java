package com.analytical.amr.repository;

import com.analytical.amr.entity.Isolate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for chart data queries.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Repository
public interface ChartRepository extends JpaRepository<Isolate, Long> {

        /** Queries yearly resistance and susceptibility rates, optionally filtered by antibiotic classes and countries. */
    @Query(value = """
            SELECT
            m.year,
            ROUND(CAST(SUM(m.resistant_count) AS DECIMAL) * 100 / NULLIF(SUM(m.total_samples), 0), 2) as resistance_rate,
            ROUND(CAST(SUM(m.susceptible_count) AS DECIMAL) * 100 / NULLIF(SUM(m.total_samples), 0), 2) as susceptibility_rate,
            SUM(m.total_samples) as total_samples
            FROM mv_chart_trend_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.year
            HAVING SUM(m.total_samples) > 0
            ORDER BY m.year
            """, nativeQuery = true)
    List<Object[]> findResistanceTrendFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads yearly resistance trend from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT
            year,
            ROUND(CAST(resistant_count AS DECIMAL) * 100 / NULLIF(total_samples, 0), 2) as resistance_rate,
            ROUND(CAST(susceptible_count AS DECIMAL) * 100 / NULLIF(total_samples, 0), 2) as susceptibility_rate,
            total_samples
            FROM mv_chart_trend_yearly
            ORDER BY year
            """, nativeQuery = true)
    List<Object[]> findResistanceTrendCached();

        /** Queries specimen source distribution counts, optionally filtered by antibiotic classes and countries. */
    @Query(value = """
            SELECT m.source_name, SUM(m.total_count) as count
            FROM mv_chart_source_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.source_name
            ORDER BY count DESC
            LIMIT 10
            """, nativeQuery = true)
    List<Object[]> findSourceDistributionFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads source distribution from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT source_name, total_count
            FROM mv_chart_source_distribution
            ORDER BY total_count DESC
            LIMIT 10
            """, nativeQuery = true)
    List<Object[]> findSourceDistributionCached();

    /** Queries source resistance rates with resistance/susceptibility counts, optionally filtered. */
    @Query(value = """
            SELECT m.source_name, SUM(m.total_samples) AS total_samples,
                   SUM(m.resistant_count) AS resistant_count,
                   SUM(m.susceptible_count) AS susceptible_count
            FROM mv_chart_source_resistance_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.source_name
            ORDER BY total_samples DESC
            LIMIT 10
            """, nativeQuery = true)
    List<Object[]> findSourceResistanceRatesFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads source resistance rates from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT source_name, total_samples, resistant_count, susceptible_count
            FROM mv_chart_source_resistance_distribution
            ORDER BY total_samples DESC
            LIMIT 10
            """, nativeQuery = true)
    List<Object[]> findSourceResistanceRatesCached();

        /** Queries age group distribution counts, optionally filtered by antibiotic classes and countries. */
    @Query(value = """
            SELECT m.age_group, SUM(m.total_count) as count
            FROM mv_chart_age_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.age_group
            ORDER BY count DESC
            """, nativeQuery = true)
    List<Object[]> findAgeDistributionFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads age distribution from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT age_group, total_count
            FROM mv_chart_age_distribution
            ORDER BY total_count DESC
            """, nativeQuery = true)
    List<Object[]> findAgeDistributionCached();

    /** Queries age-group resistance rates with resistance/susceptibility counts, optionally filtered. */
    @Query(value = """
            SELECT m.age_group, SUM(m.total_samples) AS total_samples,
                   SUM(m.resistant_count) AS resistant_count,
                   SUM(m.susceptible_count) AS susceptible_count
            FROM mv_chart_age_resistance_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.age_group
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findAgeResistanceRatesFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads age-group resistance rates from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT age_group, total_samples, resistant_count, susceptible_count
            FROM mv_chart_age_resistance_distribution
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findAgeResistanceRatesCached();

    /** Queries gender distribution with resistance/susceptibility counts, optionally filtered. */
    @Query(value = """
            SELECT m.gender, SUM(m.total_samples) AS total_samples,
                   SUM(m.resistant_count) AS resistant_count,
                   SUM(m.susceptible_count) AS susceptible_count
            FROM mv_chart_gender_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.gender
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findGenderDistributionFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads gender distribution from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT gender, total_samples, resistant_count, susceptible_count
            FROM mv_chart_gender_distribution
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findGenderDistributionCached();

    /** Queries patient type distribution with resistance/susceptibility counts, optionally filtered. */
    @Query(value = """
            SELECT m.patient_type, SUM(m.total_samples) AS total_samples,
                   SUM(m.resistant_count) AS resistant_count,
                   SUM(m.susceptible_count) AS susceptible_count
            FROM mv_chart_patient_type_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.patient_type
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findPatientTypeDistributionFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads patient type distribution from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT patient_type, total_samples, resistant_count, susceptible_count
            FROM mv_chart_patient_type_distribution
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findPatientTypeDistributionCached();

    /** Queries AWaRe category distribution filtered. */
    @Query(value = """
            SELECT m.category, SUM(m.total_samples) AS total_samples,
                   SUM(m.resistant_count) AS resistant_count,
                   SUM(m.susceptible_count) AS susceptible_count
            FROM mv_chart_aware_dim m
            WHERE (COALESCE(array_length(:antibioticClasses, 1), 0) = 0 OR m.drug_class = ANY(:antibioticClasses))
            AND (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.category
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findAwareDistributionFiltered(
            @Param("antibioticClasses") String[] antibioticClasses,
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads AWaRe category distribution from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT category, total_samples, resistant_count, susceptible_count
            FROM mv_chart_aware_distribution
            ORDER BY total_samples DESC
            """, nativeQuery = true)
    List<Object[]> findAwareDistributionCached();

    /** Queries top detected resistance genes filtered. */
    @Query(value = """
            SELECT m.gene_name, m.gene_family, SUM(m.detection_count) AS detection_count
            FROM mv_chart_gene_dim m
            WHERE (COALESCE(array_length(:pathogenGenus, 1), 0) = 0 OR m.pathogen_genus = ANY(:pathogenGenus))
            AND (COALESCE(array_length(:countries, 1), 0) = 0 OR m.country_iso3 = ANY(:countries))
            GROUP BY m.gene_name, m.gene_family
            ORDER BY detection_count DESC
            LIMIT 15
            """, nativeQuery = true)
    List<Object[]> findGeneDistributionFiltered(
            @Param("pathogenGenus") String[] pathogenGenus,
            @Param("countries") String[] countries);

    /** Reads top detected resistance genes from materialized view for unfiltered requests. */
    @Query(value = """
            SELECT gene_name, gene_family, detection_count
            FROM mv_chart_gene_distribution
            ORDER BY detection_count DESC
            LIMIT 15
            """, nativeQuery = true)
    List<Object[]> findGeneDistributionCached();
}
