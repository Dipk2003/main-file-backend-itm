package com.itech.itech_backend.modules.core.service;

import com.itech.itech_backend.modules.shared.model.ActivityLog;
import com.itech.itech_backend.modules.shared.repository.ActivityLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Enterprise Audit Logging Service
 * 
 * Provides comprehensive audit trail functionality for security and compliance.
 * Implements enterprise-grade logging as per architecture requirements.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLoggingService {

    private final ActivityLogRepository activityLogRepository;
    
    /**
     * Log authentication events
     */
    @Async
    @Transactional
    public void logAuthEvent(String action, String userEmail, String userRole, 
                            String subdomain, boolean success, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("success", success);
        details.put("subdomain", subdomain);
        details.put("timestamp", LocalDateTime.now().toString());
        details.put("loginMethod", "password");
        
        if (!success) {
            details.put("failureReason", "Invalid credentials");
        }
        
        logActivity(action, userEmail, userRole, "USER", userEmail, 
                   subdomain, details, request);
        
        log.info("🔐 Auth event logged: {} for {} - Success: {}", action, userEmail, success);
    }
    
    /**
     * Log OTP events
     */
    @Async
    @Transactional
    public void logOtpEvent(String action, String contact, String userRole, 
                           boolean success, String failureReason, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("success", success);
        details.put("contact", maskSensitiveInfo(contact));
        details.put("timestamp", LocalDateTime.now().toString());
        
        if (!success && StringUtils.hasText(failureReason)) {
            details.put("failureReason", failureReason);
        }
        
        logActivity(action, contact, userRole, "OTP", null, 
                   extractSubdomainFromRequest(request), details, request);
        
        log.info("📱 OTP event logged: {} for {} - Success: {}", action, maskSensitiveInfo(contact), success);
    }
    
    /**
     * Log subdomain access events
     */
    @Async
    @Transactional
    public void logSubdomainAccess(String userEmail, String userRole, String subdomain, 
                                  boolean accessGranted, String redirectUrl, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("accessGranted", accessGranted);
        details.put("subdomain", subdomain);
        details.put("userRole", userRole);
        details.put("timestamp", LocalDateTime.now().toString());
        
        if (!accessGranted && StringUtils.hasText(redirectUrl)) {
            details.put("redirectUrl", redirectUrl);
            details.put("reason", "Role not authorized for subdomain");
        }
        
        String action = accessGranted ? "SUBDOMAIN_ACCESS_GRANTED" : "SUBDOMAIN_ACCESS_DENIED";
        
        logActivity(action, userEmail, userRole, "SUBDOMAIN", subdomain, 
                   subdomain, details, request);
        
        log.info("🌐 Subdomain access logged: {} for {} on {} - Access: {}", 
                action, userEmail, subdomain, accessGranted);
    }
    
    /**
     * Log admin operations
     */
    @Async
    @Transactional
    public void logAdminOperation(String action, String adminEmail, String adminRole, 
                                 String targetResource, String resourceId, 
                                 Map<String, Object> operationDetails, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("adminRole", adminRole);
        details.put("targetResource", targetResource);
        details.put("operation", action);
        details.put("timestamp", LocalDateTime.now().toString());
        
        if (operationDetails != null) {
            details.putAll(operationDetails);
        }
        
        logActivity(action, adminEmail, adminRole, targetResource, resourceId, 
                   extractSubdomainFromRequest(request), details, request);
        
        log.warn("⚡ ADMIN OPERATION: {} by {} on {} [ID: {}]", 
                action, adminEmail, targetResource, resourceId);
    }
    
    /**
     * Log security events
     */
    @Async
    @Transactional
    public void logSecurityEvent(String eventType, String userEmail, String userRole, 
                               String details, String severity, HttpServletRequest request) {
        Map<String, Object> eventDetails = new HashMap<>();
        eventDetails.put("eventType", eventType);
        eventDetails.put("severity", severity);
        eventDetails.put("details", details);
        eventDetails.put("timestamp", LocalDateTime.now().toString());
        eventDetails.put("requiresInvestigation", "HIGH".equals(severity));
        
        logActivity(eventType, userEmail, userRole, "SECURITY", eventType, 
                   extractSubdomainFromRequest(request), eventDetails, request);
        
        log.warn("🚨 SECURITY EVENT [{}]: {} - User: {} - Details: {}", 
                severity, eventType, userEmail, details);
    }
    
    /**
     * Log user management operations
     */
    @Async
    @Transactional
    public void logUserManagement(String action, String adminEmail, String adminRole,
                                 String targetUserEmail, String targetUserRole,
                                 Map<String, Object> changes, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("adminEmail", adminEmail);
        details.put("adminRole", adminRole);
        details.put("targetUserEmail", targetUserEmail);
        details.put("targetUserRole", targetUserRole);
        details.put("action", action);
        details.put("timestamp", LocalDateTime.now().toString());
        
        if (changes != null && !changes.isEmpty()) {
            details.put("changes", changes);
        }
        
        logActivity(action, adminEmail, adminRole, "USER_MANAGEMENT", targetUserEmail, 
                   extractSubdomainFromRequest(request), details, request);
        
        log.info("👥 User management logged: {} by {} on user {}", 
                action, adminEmail, targetUserEmail);
    }
    
    /**
     * Log data access events
     */
    @Async
    @Transactional
    public void logDataAccess(String userEmail, String userRole, String dataType, 
                             String operation, String resourceId, boolean success, 
                             HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        details.put("dataType", dataType);
        details.put("operation", operation);
        details.put("success", success);
        details.put("timestamp", LocalDateTime.now().toString());
        
        String action = String.format("DATA_%s_%s", operation.toUpperCase(), 
                                    success ? "SUCCESS" : "FAILED");
        
        logActivity(action, userEmail, userRole, dataType, resourceId, 
                   extractSubdomainFromRequest(request), details, request);
        
        log.info("📊 Data access logged: {} {} on {} [ID: {}] - Success: {}", 
                operation, dataType, userEmail, resourceId, success);
    }
    
    /**
     * Core activity logging method
     */
    @Transactional
    private void logActivity(String action, String userEmail, String userRole, 
                           String resourceType, String resourceId, String subdomain,
                           Map<String, Object> details, HttpServletRequest request) {
        try {
            ActivityLog activityLog = ActivityLog.builder()
                .action(action)
                .userEmail(userEmail)
                .description(details != null ? details.toString() : "")
                .entityType(resourceType)
                .entityId(resourceId != null ? Long.parseLong(resourceId) : null)
                .ipAddress(getClientIpAddress(request))
                .userAgent(getUserAgent(request))
                .build();
            
            activityLogRepository.save(activityLog);
            
        } catch (Exception e) {
            // Don't throw exception - logging should not break the main flow
            log.error("❌ Failed to save activity log: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Get recent activities for user
     */
    public List<ActivityLog> getRecentUserActivities(String userEmail, int limit) {
        return activityLogRepository.findTop10ByUserEmailOrderByCreatedAtDesc(userEmail);
    }
    
    /**
     * Get security events by severity
     */
    public List<ActivityLog> getSecurityEventsBySeverity(String severity, LocalDateTime since) {
        return activityLogRepository.findSecurityEventsBySeveritySince(severity, since);
    }
    
    /**
     * Get failed login attempts
     */
    public List<ActivityLog> getFailedLoginAttempts(String userEmail, LocalDateTime since) {
        return activityLogRepository.findFailedLoginAttempts(userEmail, since);
    }
    
    /**
     * Get admin operations
     */
    public List<ActivityLog> getAdminOperations(LocalDateTime since) {
        return activityLogRepository.findAdminOperationsSince(since);
    }
    
    /**
     * Count events by action in time period
     */
    public long countEventsByAction(String action, LocalDateTime since) {
        return activityLogRepository.countByActionAndCreatedAtAfter(action, since);
    }
    
    /**
     * Get audit summary for dashboard
     */
    public Map<String, Object> getAuditSummary(LocalDateTime since) {
        Map<String, Object> summary = new HashMap<>();
        
        summary.put("totalEvents", activityLogRepository.countByCreatedAtAfter(since));
        summary.put("loginAttempts", countEventsByAction("LOGIN_ATTEMPT", since));
        summary.put("failedLogins", countEventsByAction("LOGIN_FAILED", since));
        summary.put("subdomainAccess", countEventsByAction("SUBDOMAIN_ACCESS_GRANTED", since));
        summary.put("accessDenials", countEventsByAction("SUBDOMAIN_ACCESS_DENIED", since));
        summary.put("adminOperations", activityLogRepository.countAdminOperationsSince(since));
        summary.put("securityEvents", activityLogRepository.countSecurityEventsSince(since));
        
        // Calculate login success rate
        long totalLogins = countEventsByAction("LOGIN_ATTEMPT", since);
        long failedLogins = countEventsByAction("LOGIN_FAILED", since);
        double successRate = totalLogins > 0 ? ((double)(totalLogins - failedLogins) / totalLogins) * 100 : 100.0;
        summary.put("loginSuccessRate", Math.round(successRate * 100.0) / 100.0);
        
        summary.put("period", since.toString());
        summary.put("generatedAt", LocalDateTime.now().toString());
        
        return summary;
    }
    
    /**
     * Clean old audit logs (for compliance and storage management)
     */
    @Transactional
    public void cleanOldLogs(int retentionDays) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
        activityLogRepository.deleteByCreatedAtBefore(cutoffDate);
        log.info("🧹 Cleaned old audit logs older than {} days", retentionDays);
    }
    
    /**
     * Helper methods
     */
    private String getClientIpAddress(HttpServletRequest request) {
        if (request == null) return "SYSTEM";
        
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        String xRealIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(xRealIp)) {
            return xRealIp.trim();
        }
        
        return request.getRemoteAddr();
    }
    
    private String getUserAgent(HttpServletRequest request) {
        if (request == null) return "SYSTEM";
        return request.getHeader("User-Agent");
    }
    
    private String extractSubdomainFromRequest(HttpServletRequest request) {
        if (request == null) return null;
        
        String host = request.getHeader("Host");
        if (!StringUtils.hasText(host)) return null;
        
        if (host.contains(".")) {
            String[] parts = host.split("\\.");
            if (parts.length > 1 && !parts[0].equals("www")) {
                return parts[0];
            }
        }
        
        return null;
    }
    
    private String maskSensitiveInfo(String info) {
        if (!StringUtils.hasText(info)) return "N/A";
        
        if (info.contains("@")) {
            // Email masking
            String[] parts = info.split("@");
            if (parts.length == 2) {
                String username = parts[0];
                String domain = parts[1];
                String maskedUsername = username.length() > 2 ? 
                    username.substring(0, 2) + "*".repeat(username.length() - 2) : username;
                return maskedUsername + "@" + domain;
            }
        } else if (info.matches("\\d+")) {
            // Phone number masking
            if (info.length() > 4) {
                return info.substring(0, 2) + "*".repeat(info.length() - 4) + 
                       info.substring(info.length() - 2);
            }
        }
        
        return info;
    }
}