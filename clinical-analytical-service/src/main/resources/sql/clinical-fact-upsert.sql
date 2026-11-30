INSERT INTO fact_amr (fact_id, culture_order_id, patient_id, organism_id, antibiotic_id,
                        culture_description, ward, susceptibility, resistant_time_to_culture,
                        had_same_class_exposure, min_days_same_class, had_diff_class_exposure,
                        min_days_diff_class, had_prior_same_organism, min_days_prior_same_organism,
                        had_prior_diff_organism, min_days_prior_diff_organism, result_observed_at,
                        result_is_preliminary, result_conflict, is_active,
                        site, job_id, loaded_by, loaded_at)
                    VALUES (nextval('fact_amr_fact_id_seq'), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
ON CONFLICT (job_id, patient_id, culture_order_id, organism_id, antibiotic_id) DO UPDATE SET
    susceptibility = CASE
        WHEN EXCLUDED.result_conflict THEN CASE WHEN ((EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
 OR (NOT (fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
     AND fact_amr.result_observed_at IS NOT NULL
     AND (EXCLUDED.result_observed_at IS NULL OR fact_amr.result_observed_at > EXCLUDED.result_observed_at))) THEN fact_amr.susceptibility ELSE NULL END
        WHEN fact_amr.result_conflict THEN CASE WHEN ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at))) THEN EXCLUDED.susceptibility ELSE NULL END
        WHEN fact_amr.susceptibility IS NULL THEN EXCLUDED.susceptibility
        WHEN EXCLUDED.susceptibility IS NULL OR fact_amr.susceptibility = EXCLUDED.susceptibility THEN fact_amr.susceptibility
        WHEN ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at))) THEN EXCLUDED.susceptibility
        WHEN ((EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
 OR (NOT (fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
     AND fact_amr.result_observed_at IS NOT NULL
     AND (EXCLUDED.result_observed_at IS NULL OR fact_amr.result_observed_at > EXCLUDED.result_observed_at))) THEN fact_amr.susceptibility
        ELSE NULL END,
    result_conflict = CASE
        WHEN EXCLUDED.result_conflict THEN NOT ((EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
 OR (NOT (fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
     AND fact_amr.result_observed_at IS NOT NULL
     AND (EXCLUDED.result_observed_at IS NULL OR fact_amr.result_observed_at > EXCLUDED.result_observed_at)))
        WHEN fact_amr.result_conflict THEN NOT ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at)))
        WHEN fact_amr.susceptibility IS NULL OR EXCLUDED.susceptibility IS NULL
            OR fact_amr.susceptibility = EXCLUDED.susceptibility THEN FALSE
        WHEN ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at))) OR ((EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
 OR (NOT (fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
     AND fact_amr.result_observed_at IS NOT NULL
     AND (EXCLUDED.result_observed_at IS NULL OR fact_amr.result_observed_at > EXCLUDED.result_observed_at))) THEN FALSE
        ELSE TRUE END,
    result_observed_at = CASE
        WHEN NOT fact_amr.result_conflict AND NOT EXCLUDED.result_conflict
            AND EXCLUDED.susceptibility IS NULL THEN fact_amr.result_observed_at
        WHEN NOT fact_amr.result_conflict AND NOT EXCLUDED.result_conflict
            AND fact_amr.susceptibility IS NULL THEN EXCLUDED.result_observed_at
        WHEN ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at))) THEN EXCLUDED.result_observed_at ELSE fact_amr.result_observed_at END,
    result_is_preliminary = CASE
        WHEN NOT fact_amr.result_conflict AND NOT EXCLUDED.result_conflict
            AND EXCLUDED.susceptibility IS NULL THEN fact_amr.result_is_preliminary
        WHEN NOT fact_amr.result_conflict AND NOT EXCLUDED.result_conflict
            AND fact_amr.susceptibility IS NULL THEN EXCLUDED.result_is_preliminary
        WHEN ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at))) THEN EXCLUDED.result_is_preliminary ELSE fact_amr.result_is_preliminary END
WHERE EXCLUDED.result_conflict OR fact_amr.result_conflict
    OR fact_amr.susceptibility IS DISTINCT FROM EXCLUDED.susceptibility
    OR ((fact_amr.result_is_preliminary IS TRUE AND EXCLUDED.result_is_preliminary IS FALSE)
 OR (NOT (EXCLUDED.result_is_preliminary IS TRUE AND fact_amr.result_is_preliminary IS FALSE)
     AND EXCLUDED.result_observed_at IS NOT NULL
     AND (fact_amr.result_observed_at IS NULL OR EXCLUDED.result_observed_at > fact_amr.result_observed_at)))
