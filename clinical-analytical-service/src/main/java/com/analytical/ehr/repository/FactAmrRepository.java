package com.analytical.ehr.repository;

import com.analytical.ehr.dto.ScatterExposureRangeRow;
import com.analytical.ehr.dto.ScatterPointRow;
import com.analytical.ehr.entity.FactAmr;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository for EHR AMR fact-table operations.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
public interface FactAmrRepository extends JpaRepository<FactAmr, Long> {

    /**
     * Fetches all active fact rows from the antibiogram materialized view.
     */
    @Query(value = """
            select
                organism_name as organismName,
                antibiotic_name as antibioticName,
                antibiotic_class as antibioticClass,
                culture_order_id as cultureOrderId,
                susceptibility as susceptibility
            from mv_ehr_antibiogram_fact
            """, nativeQuery = true)
    List<AntibiogramFactViewRow> findAllAntibiogramFactRows();

        /**
         * Fetches distinct organism names for EHR antibiogram metadata.
         */
        @Query(value = """
            select distinct organism_name
            from mv_ehr_antibiogram_fact
            order by organism_name
            """, nativeQuery = true)
        List<String> findDistinctAntibiogramOrganisms();

        /**
         * Fetches distinct antibiotic names for EHR antibiogram metadata.
         */
        @Query(value = """
            select distinct antibiotic_name
            from mv_ehr_antibiogram_fact
            order by antibiotic_name
            """, nativeQuery = true)
        List<String> findDistinctAntibiogramAntibiotics();

    /**
     * Fetches all fact rows for one job and one culture order.
     */
    List<FactAmr> findByJobIdAndCultureOrderId(String jobId, String cultureOrderId);

    /**
     * Fetches min/max exposure days for antibiotic vs organism exposure groups.
     */
    @Query(value = """
            select
                exposure_group as exposureGroup,
                min(day_value) as minDay,
                max(day_value) as maxDay
            from (
                select f.min_days_same_class as day_value, 'antibiotic' as exposure_group
                from fact_amr f
                join dim_organism o on o.organism_id = f.organism_id
                join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                where f.is_active = true
                    and f.had_same_class_exposure = true
                    and f.min_days_same_class between 0 and 200
                    and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                    and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                    and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                union all
                select f.min_days_diff_class as day_value, 'antibiotic' as exposure_group
                from fact_amr f
                join dim_organism o on o.organism_id = f.organism_id
                join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                where f.is_active = true
                    and f.had_diff_class_exposure = true
                    and f.min_days_diff_class between 0 and 200
                    and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                    and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                    and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                union all
                select f.min_days_prior_same_organism as day_value, 'organism' as exposure_group
                from fact_amr f
                join dim_organism o on o.organism_id = f.organism_id
                join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                where f.is_active = true
                    and f.had_prior_same_organism = true
                    and f.min_days_prior_same_organism between 0 and 200
                    and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                    and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                    and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                union all
                select f.min_days_prior_diff_organism as day_value, 'organism' as exposure_group
                from fact_amr f
                join dim_organism o on o.organism_id = f.organism_id
                join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                where f.is_active = true
                    and f.had_prior_diff_organism = true
                    and f.min_days_prior_diff_organism between 0 and 200
                    and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                    and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                    and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            ) ranges
            group by exposure_group
            """, nativeQuery = true)
    List<ScatterExposureRangeRow> findScatterExposureRangesFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

    /**
     * Fetches min/max exposure days for antibiotic vs organism exposure groups from the cached view.
     */
    @Query(value = """
            select
                exposure_group as exposureGroup,
                min(day_value) as minDay,
                max(day_value) as maxDay
            from mv_ehr_scatter_day_summary
            group by exposure_group
            """, nativeQuery = true)
    List<ScatterExposureRangeRow> findScatterExposureRangesCached();

    @Query(value = """
                        select
                            (f.min_days_same_class - (f.min_days_same_class % :antibioticBucketSize)) as x,
                            round(
                                (cast(sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as decimal) * 100)
                                / nullif(count(*), 0),
                                2
                            ) as y,
                            count(*) as totalCount,
                            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
                            'same' as exposureType,
                            'antibiotic' as exposureGroup
                        from fact_amr f
                        join dim_organism o on o.organism_id = f.organism_id
                        join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                        where f.is_active = true
                            and f.had_same_class_exposure = true
                            and f.min_days_same_class between 0 and 200
                            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                        group by 1
                        having count(*) > 0
                        union all
                        select
                            (f.min_days_diff_class - (f.min_days_diff_class % :antibioticBucketSize)) as x,
                            round(
                                (cast(sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as decimal) * 100)
                                / nullif(count(*), 0),
                                2
                            ) as y,
                            count(*) as totalCount,
                            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
                            'different' as exposureType,
                            'antibiotic' as exposureGroup
                        from fact_amr f
                        join dim_organism o on o.organism_id = f.organism_id
                        join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                        where f.is_active = true
                            and f.had_diff_class_exposure = true
                            and f.min_days_diff_class between 0 and 200
                            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                        group by 1
                        having count(*) > 0
                        union all
                        select
                            (f.min_days_prior_same_organism - (f.min_days_prior_same_organism % :organismBucketSize)) as x,
                            round(
                                (cast(sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as decimal) * 100)
                                / nullif(count(*), 0),
                                2
                            ) as y,
                            count(*) as totalCount,
                            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
                            'same' as exposureType,
                            'organism' as exposureGroup
                        from fact_amr f
                        join dim_organism o on o.organism_id = f.organism_id
                        join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                        where f.is_active = true
                            and f.had_prior_same_organism = true
                            and f.min_days_prior_same_organism between 0 and 200
                            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                        group by 1
                        having count(*) > 0
                        union all
                        select
                            (f.min_days_prior_diff_organism - (f.min_days_prior_diff_organism % :organismBucketSize)) as x,
                            round(
                                (cast(sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as decimal) * 100)
                                / nullif(count(*), 0),
                                2
                            ) as y,
                            count(*) as totalCount,
                            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
                            'different' as exposureType,
                            'organism' as exposureGroup
                        from fact_amr f
                        join dim_organism o on o.organism_id = f.organism_id
                        join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
                        where f.is_active = true
                            and f.had_prior_diff_organism = true
                            and f.min_days_prior_diff_organism between 0 and 200
                            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                        group by 1
                        having count(*) > 0
                        order by exposureGroup, exposureType, x
                        """, nativeQuery = true)
    List<ScatterPointRow> findScatterPointsFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics,
            @Param("antibioticBucketSize") Integer antibioticBucketSize,
            @Param("organismBucketSize") Integer organismBucketSize);

    @Query(value = """
            select
                (day_value - (day_value % :antibioticBucketSize)) as x,
                round(
                    (cast(sum(resistant_count) as decimal) * 100)
                    / nullif(sum(total_count), 0),
                    2
                ) as y,
                sum(total_count) as totalCount,
                sum(resistant_count) as resistantCount,
                exposure_type as exposureType,
                exposure_group as exposureGroup
            from mv_ehr_scatter_day_summary
            where exposure_group = 'antibiotic'
            group by exposure_type, exposure_group, 1
            having sum(total_count) > 0
            union all
            select
                (day_value - (day_value % :organismBucketSize)) as x,
                round(
                    (cast(sum(resistant_count) as decimal) * 100)
                    / nullif(sum(total_count), 0),
                    2
                ) as y,
                sum(total_count) as totalCount,
                sum(resistant_count) as resistantCount,
                exposure_type as exposureType,
                exposure_group as exposureGroup
            from mv_ehr_scatter_day_summary
            where exposure_group = 'organism'
            group by exposure_type, exposure_group, 1
            having sum(total_count) > 0
            order by exposureGroup, exposureType, x
            """, nativeQuery = true)
    List<ScatterPointRow> findScatterPointsCached(
            @Param("antibioticBucketSize") Integer antibioticBucketSize,
            @Param("organismBucketSize") Integer organismBucketSize);

        /** Returns ward-level resistance summary with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(cast(f.ward as text), 'Unknown') as ward,
            count(*) as totalCount,
            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
            sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptibleCount,
            sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediateCount
            from fact_amr f
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findWardResistanceSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns ward-level resistance summary from the materialized view. */
        @Query(value = """
            select ward, total_count, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_ward_resistance_summary
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findWardResistanceSummaryCached();

        /** Returns age-group resistance summary with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(nullif(trim(p.age_group), ''), 'Unknown') as age_group,
            count(*) as totalCount,
            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
            sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptibleCount,
            sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediateCount
            from fact_amr f
            join dim_patient p on p.patient_id = f.patient_id
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findAgeResistanceSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns age-group resistance summary from the materialized view. */
        @Query(value = """
            select age_group, total_count, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_age_resistance_summary
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findAgeResistanceSummaryCached();

        /** Returns gender resistance summary with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(nullif(trim(p.gender), ''), 'Unknown') as gender,
            count(*) as totalCount,
            sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistantCount,
            sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptibleCount,
            sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediateCount
            from fact_amr f
            join dim_patient p on p.patient_id = f.patient_id
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findGenderResistanceSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns gender resistance summary from the materialized view. */
        @Query(value = """
            select gender, total_count, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_gender_resistance_summary
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findGenderResistanceSummaryCached();

        /** Returns gender distribution with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(nullif(trim(p.gender), ''), 'Unknown') as gender,
            count(*) as totalCount
            from fact_amr f
            join dim_patient p on p.patient_id = f.patient_id
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findGenderDistributionFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns gender distribution from the materialized view. */
        @Query(value = """
            select gender, total_count
            from mv_ehr_gender_distribution
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findGenderDistributionCached();

        /** Returns ward distribution with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(cast(f.ward as text), 'Unknown') as ward,
            count(*) as totalCount
            from fact_amr f
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findWardDistributionFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns ward distribution from the materialized view. */
        @Query(value = """
            select ward, total_count
            from mv_ehr_ward_distribution
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findWardDistributionCached();

        /** Returns age-group distribution with optional organism/antibiotic filters. */
        @Query(value = """
            select
            coalesce(nullif(trim(p.age_group), ''), 'Unknown') as age_group,
            count(*) as totalCount
            from fact_amr f
            join dim_patient p on p.patient_id = f.patient_id
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
            and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
            and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
            and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by totalCount desc
            """, nativeQuery = true)
        List<Object[]> findAgeDistributionFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns age-group distribution from the materialized view. */
        @Query(value = """
            select age_group, total_count
            from mv_ehr_age_distribution
            order by total_count desc
            """, nativeQuery = true)
        List<Object[]> findAgeDistributionCached();

        /** Returns AWaRe category summary filtered. */
        @Query(value = """
            select
                coalesce(nullif(trim(a.aware_classification), ''), 'Unknown') as category,
                count(*) as total_samples,
                sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistant_count,
                sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptible_count,
                sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediate_count
            from fact_amr f
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
              and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
              and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
              and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by total_samples desc
            """, nativeQuery = true)
        List<Object[]> findAwareSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns AWaRe category summary from the materialized view. */
        @Query(value = """
            select category, total_samples, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_aware_summary
            order by total_samples desc
            """, nativeQuery = true)
        List<Object[]> findAwareSummaryCached();

        /** Returns culture source summary filtered. */
        @Query(value = """
            select
                coalesce(nullif(trim(f.culture_description), ''), 'Unknown') as category,
                count(*) as total_samples,
                sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistant_count,
                sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptible_count,
                sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediate_count
            from fact_amr f
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
              and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
              and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
              and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by total_samples desc
            """, nativeQuery = true)
        List<Object[]> findCultureSourceSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns culture source summary from the materialized view. */
        @Query(value = """
            select category, total_samples, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_culture_source_summary
            order by total_samples desc
            """, nativeQuery = true)
        List<Object[]> findCultureSourceSummaryCached();

        /** Returns stay duration resistance summary filtered. */
        @Query(value = """
            select
                case
                    when f.resistant_time_to_culture <= 2 then '0-2 days'
                    when f.resistant_time_to_culture between 3 and 7 then '3-7 days'
                    when f.resistant_time_to_culture between 8 and 14 then '8-14 days'
                    else '>14 days'
                end as category,
                count(*) as total_samples,
                sum(case when f.susceptibility = 'Resistant' then 1 else 0 end) as resistant_count,
                sum(case when f.susceptibility = 'Susceptible' then 1 else 0 end) as susceptible_count,
                sum(case when f.susceptibility = 'Intermediate' then 1 else 0 end) as intermediate_count
            from fact_amr f
            join dim_organism o on o.organism_id = f.organism_id
            join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id
            where f.is_active = true
              and f.resistant_time_to_culture is not null
              and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
              and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
              and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
            group by 1
            order by 1
            """, nativeQuery = true)
        List<Object[]> findStayDurationSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns stay duration resistance summary from the materialized view. */
        @Query(value = """
            select category, total_samples, resistant_count, susceptible_count, intermediate_count
            from mv_ehr_stay_duration_summary
            order by category
            """, nativeQuery = true)
        List<Object[]> findStayDurationSummaryCached();

        /** Returns MDR spectrum summary filtered. */
        @Query(value = """
            with culture_class_res as (
                select
                    f.culture_order_id,
                    count(distinct a.antibiotic_class) filter (where f.susceptibility = 'Resistant' and a.antibiotic_class is not null and lower(trim(a.antibiotic_class)) <> 'unknown') as resistant_classes
                from fact_amr f
                join dim_organism o on o.organism_id = f.organism_id
                join dim_antibiotic a on f.antibiotic_id = a.antibiotic_id
                where f.is_active = true
                  and f.susceptibility in ('Susceptible', 'Intermediate', 'Resistant')
                  and (coalesce(array_length(:organisms, 1), 0) = 0 or o.organism_name = any(:organisms))
                  and (coalesce(array_length(:antibiotics, 1), 0) = 0 or a.antibiotic_name = any(:antibiotics))
                group by f.job_id, f.patient_id, f.culture_order_id
            )
            select
                case
                    when resistant_classes = 0 then '0 known resistant classes'
                    when resistant_classes between 1 and 2 then '1-2 known resistant classes'
                    when resistant_classes between 3 and 4 then '3-4 known resistant classes'
                    else '5+ known resistant classes'
                end as category,
                count(*) as total_samples
            from culture_class_res
            group by 1
            order by 2 desc
            """, nativeQuery = true)
        List<Object[]> findMdrSummaryFiltered(
            @Param("organisms") String[] organisms,
            @Param("antibiotics") String[] antibiotics);

        /** Returns MDR spectrum summary from the materialized view. */
        @Query(value = """
            select category, total_samples
            from mv_ehr_mdr_summary
            order by total_samples desc
            """, nativeQuery = true)
        List<Object[]> findMdrSummaryCached();

    /**
     * Deletes all facts associated with a single job id.
     */
    @Modifying
    @Query("delete from FactAmr f where f.jobId = :jobId")
    int deleteByJobId(@Param("jobId") String jobId);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("update FactAmr f set f.isActive = :isActive where f.jobId = :jobId")
    int setActiveByJobId(@Param("jobId") String jobId, @Param("isActive") boolean isActive);
}
