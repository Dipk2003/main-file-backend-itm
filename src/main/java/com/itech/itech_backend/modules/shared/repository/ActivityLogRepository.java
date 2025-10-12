package com.itech.itech_backend.modules.shared.repository;

import com.itech.itech_backend.modules.shared.model.ActivityLog;
import com.itech.itech_backend.modules.core.model.User;
import com.itech.itech_backend.modules.admin.model.Admins;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    List<ActivityLog> findByAdminOrderByCreatedAtDesc(Admins admin);

    Page<ActivityLog> findByAdminOrderByCreatedAtDesc(Admins admin, Pageable pageable);

    List<ActivityLog> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(String entityType, Long entityId);

    @Query("SELECT al FROM ActivityLog al WHERE al.createdAt BETWEEN :startDate AND :endDate ORDER BY al.createdAt DESC")
    List<ActivityLog> findByDateRange(@Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    @Query("SELECT COUNT(al) FROM ActivityLog al WHERE al.admin = :admin AND al.createdAt >= :sinceDate")
    Long countByAdminSince(@Param("admin") Admins admin, @Param("sinceDate") LocalDateTime sinceDate);

    @Query("SELECT al.action, COUNT(al) FROM ActivityLog al GROUP BY al.action ORDER BY COUNT(al) DESC")
    List<Object[]> getActionStatistics();
    
    // Additional methods for AuditLoggingService
    List<ActivityLog> findTop10ByUserEmailOrderByCreatedAtDesc(String userEmail);
    
    @Query("SELECT al FROM ActivityLog al WHERE al.action LIKE CONCAT('%', :severity, '%') AND al.createdAt >= :since ORDER BY al.createdAt DESC")
    List<ActivityLog> findSecurityEventsBySeveritySince(@Param("severity") String severity, @Param("since") LocalDateTime since);
    
    @Query("SELECT al FROM ActivityLog al WHERE al.action LIKE '%LOGIN_FAILED%' AND al.userEmail = :userEmail AND al.createdAt >= :since ORDER BY al.createdAt DESC")
    List<ActivityLog> findFailedLoginAttempts(@Param("userEmail") String userEmail, @Param("since") LocalDateTime since);
    
    @Query("SELECT al FROM ActivityLog al WHERE al.action LIKE '%ADMIN%' AND al.createdAt >= :since ORDER BY al.createdAt DESC")
    List<ActivityLog> findAdminOperationsSince(@Param("since") LocalDateTime since);
    
    Long countByActionAndCreatedAtAfter(String action, LocalDateTime timestamp);
    
    Long countByCreatedAtAfter(LocalDateTime timestamp);
    
    @Query("SELECT COUNT(al) FROM ActivityLog al WHERE al.action LIKE '%ADMIN%' AND al.createdAt >= :since")
    Long countAdminOperationsSince(@Param("since") LocalDateTime since);
    
    @Query("SELECT COUNT(al) FROM ActivityLog al WHERE al.action LIKE '%SECURITY%' AND al.createdAt >= :since")
    Long countSecurityEventsSince(@Param("since") LocalDateTime since);
    
    @Modifying
    @Query("DELETE FROM ActivityLog al WHERE al.createdAt < :timestamp")
    void deleteByCreatedAtBefore(@Param("timestamp") LocalDateTime timestamp);
}

