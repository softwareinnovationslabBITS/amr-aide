package com.aide.ingestion.repository;

import com.aide.ingestion.entity.DataUploadJob;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.entity.UploadType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public interface DataUploadJobRepository extends JpaRepository<DataUploadJob, UUID> {

    List<DataUploadJob> findAllByOrderByUploadDateDesc();

    boolean existsByFilePath(String filePath);

    List<DataUploadJob> findByStatusInAndUploadDateBefore(List<UploadStatus> statuses, LocalDateTime before);

    List<DataUploadJob> findAllByStatusIn(List<UploadStatus> statuses);

    boolean existsByTypeAndStatusIn(UploadType type, Set<UploadStatus> statuses);

    boolean existsByTypeAndStatusInAndIdNot(UploadType type, Set<UploadStatus> statuses, UUID jobId);

    @Modifying
    @Transactional
    @Query("""
        update DataUploadJob j
        set j.status = :nextStatus,
            j.updatedUser = :updatedUser,
            j.updatedDate = :updatedDate
        where j.id = :jobId and j.status = :expectedStatus
        """)
    int transitionStatusIfCurrent(
        @Param("jobId") UUID jobId,
        @Param("expectedStatus") UploadStatus expectedStatus,
        @Param("nextStatus") UploadStatus nextStatus,
        @Param("updatedUser") String updatedUser,
        @Param("updatedDate") LocalDateTime updatedDate);

    @Modifying
    @Transactional
    @Query("""
        update DataUploadJob j
        set j.status = :nextStatus,
            j.isActive = :active,
            j.updatedUser = :updatedUser,
            j.updatedDate = :updatedDate
        where j.id = :jobId and j.status = :expectedStatus
        """)
    int transitionStatusAndActiveIfCurrent(
        @Param("jobId") UUID jobId,
        @Param("expectedStatus") UploadStatus expectedStatus,
        @Param("nextStatus") UploadStatus nextStatus,
        @Param("active") boolean active,
        @Param("updatedUser") String updatedUser,
        @Param("updatedDate") LocalDateTime updatedDate);

    @Modifying
    @Transactional
    @Query("""
        update DataUploadJob j
        set j.isActive = :active,
            j.updatedUser = :updatedUser,
            j.updatedDate = :updatedDate
        where j.id = :jobId and j.status = :expectedStatus and j.isActive = :expectedActive
        """)
    int updateActiveIfCurrent(
        @Param("jobId") UUID jobId,
        @Param("expectedStatus") UploadStatus expectedStatus,
        @Param("expectedActive") boolean expectedActive,
        @Param("active") boolean active,
        @Param("updatedUser") String updatedUser,
        @Param("updatedDate") LocalDateTime updatedDate);
}

