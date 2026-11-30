package com.analytical.amr.repository;

import com.analytical.amr.entity.Isolate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IsolateRepository extends JpaRepository<Isolate, Long> {
    java.util.List<Isolate> findBySourceUploadIdAndCsvIsolateIdIn(UUID sourceUploadId, java.util.Collection<String> csvIds);


    /** Check if an isolate with the same upload source + CSV ID + year already exists. */
    boolean existsBySourceUploadIdAndCsvIsolateIdAndYearAndIsDeletedFalse(
      UUID sourceUploadId,
      String csvIsolateId,
      Integer year);

    /** Finds isolate by upload source + CSV isolate id + year regardless of deletion state. */
    Optional<Isolate> findBySourceUploadIdAndCsvIsolateIdAndYear(
      UUID sourceUploadId,
      String csvIsolateId,
      Integer year);

    /** Soft-delete isolates created by a specific source upload job. */
    @Modifying
    @Transactional
    @Query("""
            UPDATE Isolate i
            SET i.isDeleted = true,
                i.isActive = false,
                i.updatedBy = :updatedBy,
                i.updatedAt = :updatedAt
            WHERE i.sourceUploadId = :sourceUploadId
              AND i.isDeleted = false
            """)
    int softDeleteBySourceUploadId(
            @Param("sourceUploadId") UUID sourceUploadId,
            @Param("updatedBy") String updatedBy,
            @Param("updatedAt") LocalDateTime updatedAt);

        /** Toggles active state for isolates created by one source upload job. */
        @Modifying
        @Transactional
        @Query("""
          UPDATE Isolate i
          SET i.isActive = :isActive,
        i.updatedBy = :updatedBy,
        i.updatedAt = :updatedAt
          WHERE i.sourceUploadId = :sourceUploadId
            AND i.isDeleted = false
          """)
        int setActiveBySourceUploadId(
          @Param("sourceUploadId") UUID sourceUploadId,
          @Param("isActive") boolean isActive,
          @Param("updatedBy") String updatedBy,
          @Param("updatedAt") LocalDateTime updatedAt);
}
