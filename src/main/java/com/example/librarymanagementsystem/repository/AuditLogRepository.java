package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Intentionally exposes no update/delete operations for audit records. */
public interface AuditLogRepository extends Repository<AuditLog, Long> {
    <S extends AuditLog> S save(S entry);

    List<AuditLog> findTop8ByOrderByOccurredAtDescIdDesc();

    @Query(value = """
        SELECT a.* FROM audit_logs a
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR a.occurred_at >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR a.occurred_at < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:actor AS VARCHAR) IS NULL OR LOWER(a.actor) LIKE '%' || LOWER(CAST(:actor AS VARCHAR)) || '%')
          AND (CAST(:action AS VARCHAR) IS NULL OR a.action = CAST(:action AS VARCHAR))
          AND (CAST(:entityType AS VARCHAR) IS NULL OR a.entity_type = CAST(:entityType AS VARCHAR))
          AND (CAST(:entityId AS VARCHAR) IS NULL OR a.entity_id = CAST(:entityId AS VARCHAR))
        ORDER BY a.occurred_at DESC, a.id DESC
        """,
        countQuery = """
        SELECT COUNT(*) FROM audit_logs a
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR a.occurred_at >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR a.occurred_at < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:actor AS VARCHAR) IS NULL OR LOWER(a.actor) LIKE '%' || LOWER(CAST(:actor AS VARCHAR)) || '%')
          AND (CAST(:action AS VARCHAR) IS NULL OR a.action = CAST(:action AS VARCHAR))
          AND (CAST(:entityType AS VARCHAR) IS NULL OR a.entity_type = CAST(:entityType AS VARCHAR))
          AND (CAST(:entityId AS VARCHAR) IS NULL OR a.entity_id = CAST(:entityId AS VARCHAR))
        """, nativeQuery = true)
    Page<AuditLog> search(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("actor") String actor,
            @Param("action") String action,
            @Param("entityType") String entityType,
            @Param("entityId") String entityId,
            Pageable pageable);
}
