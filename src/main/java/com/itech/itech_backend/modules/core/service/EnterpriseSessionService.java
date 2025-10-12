package com.itech.itech_backend.modules.core.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Enterprise Session Management Service
 * - Database-backed session storage
 * - Device fingerprinting
 * - Concurrent session management
 * - Security monitoring integration
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseSessionService {

    private final JdbcTemplate jdbcTemplate;
    private final EnterpriseJwtService jwtService;
    
    private static final int MAX_CONCURRENT_SESSIONS = 5;
    private static final int SESSION_CLEANUP_BATCH_SIZE = 1000;
    
    /**
     * Create new session with enhanced security tracking
     */
    @Transactional
    public SessionInfo createSession(Long userId, String subdomain, HttpServletRequest request) {
        try {
            // Generate session identifiers
            String sessionId = UUID.randomUUID().toString();
            String refreshToken = UUID.randomUUID().toString();
            
            // Extract request information
            String ipAddress = getClientIpAddress(request);
            String userAgent = request.getHeader("User-Agent");
            String deviceFingerprint = generateDeviceFingerprint(request);
            
            // Parse device information
            DeviceInfo deviceInfo = parseDeviceInfo(userAgent);
            
            // Check for existing sessions and cleanup if necessary
            cleanupUserSessions(userId);
            
            // Calculate expiration times
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime expiresAt = now.plusDays(7); // 7-day session
            
            // Insert session into database
            String insertSql = """
                INSERT INTO user_sessions (
                    id, user_id, session_token, refresh_token, subdomain,
                    device_id, device_type, browser, operating_system, 
                    ip_address, user_agent, is_active, last_activity,
                    expires_at, concurrent_sessions_count, device_trusted
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(insertSql,
                UUID.randomUUID().toString(), // id
                userId,
                sessionId,
                refreshToken,
                subdomain,
                deviceFingerprint,
                deviceInfo.getDeviceType(),
                deviceInfo.getBrowser(),
                deviceInfo.getOperatingSystem(),
                ipAddress,
                userAgent,
                true, // is_active
                now,
                expiresAt,
                getCurrentSessionCount(userId) + 1,
                isDeviceTrusted(userId, deviceFingerprint)
            );
            
            // Log session creation for security monitoring
            logSecurityEvent("SESSION_CREATED", userId, sessionId, ipAddress, subdomain);
            
            return SessionInfo.builder()
                    .sessionId(sessionId)
                    .refreshToken(refreshToken)
                    .userId(userId)
                    .subdomain(subdomain)
                    .ipAddress(ipAddress)
                    .deviceFingerprint(deviceFingerprint)
                    .deviceInfo(deviceInfo)
                    .createdAt(now)
                    .expiresAt(expiresAt)
                    .isActive(true)
                    .build();
                    
        } catch (Exception e) {
            log.error("Failed to create session for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to create session", e);
        }
    }
    
    /**
     * Validate session and update activity
     */
    @Transactional
    public boolean validateAndUpdateSession(String sessionId, String expectedSubdomain) {
        try {
            String sql = """
                SELECT user_id, subdomain, expires_at, is_active, is_suspicious, device_trusted
                FROM user_sessions 
                WHERE session_token = ? AND is_active = true
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, sessionId);
            
            if (results.isEmpty()) {
                log.warn("Session not found or inactive: {}", sessionId);
                return false;
            }
            
            Map<String, Object> session = results.get(0);
            LocalDateTime expiresAt = ((java.sql.Timestamp) session.get("expires_at")).toLocalDateTime();
            String subdomain = (String) session.get("subdomain");
            boolean isSuspicious = (Boolean) session.get("is_suspicious");
            
            // Check expiration
            if (expiresAt.isBefore(LocalDateTime.now())) {
                log.warn("Session expired: {}", sessionId);
                deactivateSession(sessionId);
                return false;
            }
            
            // Check subdomain match
            if (expectedSubdomain != null && !expectedSubdomain.equals(subdomain)) {
                log.warn("Subdomain mismatch for session {}: expected {}, found {}", 
                    sessionId, expectedSubdomain, subdomain);
                return false;
            }
            
            // Check if session is marked as suspicious
            if (isSuspicious) {
                log.warn("Suspicious session used: {}", sessionId);
                return false;
            }
            
            // Update last activity
            String updateSql = "UPDATE user_sessions SET last_activity = ? WHERE session_token = ?";
            jdbcTemplate.update(updateSql, LocalDateTime.now(), sessionId);
            
            return true;
            
        } catch (Exception e) {
            log.error("Failed to validate session {}: {}", sessionId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Get session information by session ID
     */
    public Optional<SessionInfo> getSessionInfo(String sessionId) {
        try {
            String sql = """
                SELECT s.*, u.email, u.name, u.role
                FROM user_sessions s
                JOIN users u ON s.user_id = u.id
                WHERE s.session_token = ?
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, sessionId);
            
            if (results.isEmpty()) {
                return Optional.empty();
            }
            
            Map<String, Object> row = results.get(0);
            
            return Optional.of(SessionInfo.builder()
                    .sessionId(sessionId)
                    .userId(((Number) row.get("user_id")).longValue())
                    .userEmail((String) row.get("email"))
                    .userName((String) row.get("name"))
                    .userRole((String) row.get("role"))
                    .subdomain((String) row.get("subdomain"))
                    .ipAddress((String) row.get("ip_address"))
                    .deviceFingerprint((String) row.get("device_id"))
                    .isActive((Boolean) row.get("is_active"))
                    .isSuspicious((Boolean) row.get("is_suspicious"))
                    .deviceTrusted((Boolean) row.get("device_trusted"))
                    .createdAt(((java.sql.Timestamp) row.get("created_at")).toLocalDateTime())
                    .expiresAt(((java.sql.Timestamp) row.get("expires_at")).toLocalDateTime())
                    .lastActivity(((java.sql.Timestamp) row.get("last_activity")).toLocalDateTime())
                    .build());
                    
        } catch (Exception e) {
            log.error("Failed to get session info for {}: {}", sessionId, e.getMessage());
            return Optional.empty();
        }
    }
    
    /**
     * Deactivate session
     */
    @Transactional
    public void deactivateSession(String sessionId) {
        try {
            String sql = "UPDATE user_sessions SET is_active = false WHERE session_token = ?";
            int updated = jdbcTemplate.update(sql, sessionId);
            
            if (updated > 0) {
                log.info("Session deactivated: {}", sessionId);
                // Log for security monitoring
                logSecurityEvent("SESSION_DEACTIVATED", null, sessionId, null, null);
            }
            
        } catch (Exception e) {
            log.error("Failed to deactivate session {}: {}", sessionId, e.getMessage());
        }
    }
    
    /**
     * Mark session as suspicious
     */
    @Transactional
    public void markSessionSuspicious(String sessionId, String reason) {
        try {
            String sql = "UPDATE user_sessions SET is_suspicious = true WHERE session_token = ?";
            jdbcTemplate.update(sql, sessionId);
            
            log.warn("Session marked as suspicious: {} - Reason: {}", sessionId, reason);
            
            // Log security event
            logSecurityEvent("SESSION_MARKED_SUSPICIOUS", null, sessionId, null, null);
            
        } catch (Exception e) {
            log.error("Failed to mark session {} as suspicious: {}", sessionId, e.getMessage());
        }
    }
    
    /**
     * Get all active sessions for a user
     */
    public List<SessionInfo> getUserActiveSessions(Long userId) {
        try {
            String sql = """
                SELECT * FROM user_sessions 
                WHERE user_id = ? AND is_active = true AND expires_at > NOW()
                ORDER BY last_activity DESC
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            
            return results.stream()
                    .map(this::mapToSessionInfo)
                    .toList();
                    
        } catch (Exception e) {
            log.error("Failed to get active sessions for user {}: {}", userId, e.getMessage());
            return Collections.emptyList();
        }
    }
    
    /**
     * Cleanup user sessions (keep only most recent ones)
     */
    @Transactional
    public void cleanupUserSessions(Long userId) {
        try {
            int currentCount = getCurrentSessionCount(userId);
            
            if (currentCount >= MAX_CONCURRENT_SESSIONS) {
                // Keep only the most recent sessions
                String sql = """
                    UPDATE user_sessions SET is_active = false 
                    WHERE user_id = ? AND is_active = true
                    AND session_token NOT IN (
                        SELECT session_token FROM (
                            SELECT session_token FROM user_sessions 
                            WHERE user_id = ? AND is_active = true
                            ORDER BY last_activity DESC 
                            LIMIT ?
                        ) as recent_sessions
                    )
                    """;
                
                int deactivated = jdbcTemplate.update(sql, userId, userId, MAX_CONCURRENT_SESSIONS - 1);
                
                if (deactivated > 0) {
                    log.info("Deactivated {} old sessions for user {}", deactivated, userId);
                }
            }
            
        } catch (Exception e) {
            log.error("Failed to cleanup sessions for user {}: {}", userId, e.getMessage());
        }
    }
    
    /**
     * Cleanup expired sessions (maintenance task)
     */
    @Transactional
    public int cleanupExpiredSessions() {
        try {
            String sql = """
                UPDATE user_sessions 
                SET is_active = false 
                WHERE is_active = true AND expires_at < NOW()
                LIMIT ?
                """;
            
            int cleaned = jdbcTemplate.update(sql, SESSION_CLEANUP_BATCH_SIZE);
            
            if (cleaned > 0) {
                log.info("Cleaned up {} expired sessions", cleaned);
            }
            
            return cleaned;
            
        } catch (Exception e) {
            log.error("Failed to cleanup expired sessions: {}", e.getMessage());
            return 0;
        }
    }
    
    /**
     * Generate device fingerprint
     */
    private String generateDeviceFingerprint(HttpServletRequest request) {
        StringBuilder fingerprint = new StringBuilder();
        
        fingerprint.append(request.getHeader("User-Agent"));
        fingerprint.append("|");
        fingerprint.append(request.getHeader("Accept"));
        fingerprint.append("|");
        fingerprint.append(request.getHeader("Accept-Language"));
        fingerprint.append("|");
        fingerprint.append(request.getHeader("Accept-Encoding"));
        
        return Integer.toString(fingerprint.toString().hashCode());
    }
    
    /**
     * Parse device information from user agent
     */
    private DeviceInfo parseDeviceInfo(String userAgent) {
        if (userAgent == null) {
            return new DeviceInfo("Unknown", "Unknown", "Unknown");
        }
        
        String deviceType = "DESKTOP";
        String browser = "Unknown";
        String os = "Unknown";
        
        userAgent = userAgent.toLowerCase();
        
        // Detect device type
        if (userAgent.contains("mobile") || userAgent.contains("android") || userAgent.contains("iphone")) {
            deviceType = "MOBILE";
        } else if (userAgent.contains("tablet") || userAgent.contains("ipad")) {
            deviceType = "TABLET";
        }
        
        // Detect browser
        if (userAgent.contains("chrome")) {
            browser = "Chrome";
        } else if (userAgent.contains("firefox")) {
            browser = "Firefox";
        } else if (userAgent.contains("safari")) {
            browser = "Safari";
        } else if (userAgent.contains("edge")) {
            browser = "Edge";
        }
        
        // Detect OS
        if (userAgent.contains("windows")) {
            os = "Windows";
        } else if (userAgent.contains("mac")) {
            os = "MacOS";
        } else if (userAgent.contains("linux")) {
            os = "Linux";
        } else if (userAgent.contains("android")) {
            os = "Android";
        } else if (userAgent.contains("ios")) {
            os = "iOS";
        }
        
        return new DeviceInfo(deviceType, browser, os);
    }
    
    /**
     * Get client IP address considering proxy headers
     */
    private String getClientIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp.trim();
        }
        
        return request.getRemoteAddr();
    }
    
    /**
     * Check if device is trusted for user
     */
    private boolean isDeviceTrusted(Long userId, String deviceFingerprint) {
        try {
            String sql = """
                SELECT COUNT(*) FROM user_sessions 
                WHERE user_id = ? AND device_id = ? AND device_trusted = true
                """;
            
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId, deviceFingerprint);
            return count != null && count > 0;
            
        } catch (Exception e) {
            log.debug("Error checking device trust: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Get current session count for user
     */
    private int getCurrentSessionCount(Long userId) {
        try {
            String sql = """
                SELECT COUNT(*) FROM user_sessions 
                WHERE user_id = ? AND is_active = true AND expires_at > NOW()
                """;
            
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId);
            return count != null ? count : 0;
            
        } catch (Exception e) {
            log.debug("Error getting session count: {}", e.getMessage());
            return 0;
        }
    }
    
    /**
     * Log security events
     */
    private void logSecurityEvent(String eventType, Long userId, String sessionId, String ipAddress, String subdomain) {
        try {
            String sql = """
                INSERT INTO security_events (
                    id, event_type, severity, user_id, session_id, title, 
                    description, ip_address, subdomain, occurred_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                eventType,
                "LOW",
                userId,
                sessionId,
                "Session Management Event",
                eventType + " for session " + sessionId,
                ipAddress,
                subdomain,
                LocalDateTime.now()
            );
            
        } catch (Exception e) {
            log.debug("Failed to log security event: {}", e.getMessage());
            // Don't throw exception here to avoid disrupting main flow
        }
    }
    
    /**
     * Map database row to SessionInfo
     */
    private SessionInfo mapToSessionInfo(Map<String, Object> row) {
        return SessionInfo.builder()
                .sessionId((String) row.get("session_token"))
                .refreshToken((String) row.get("refresh_token"))
                .userId(((Number) row.get("user_id")).longValue())
                .subdomain((String) row.get("subdomain"))
                .ipAddress((String) row.get("ip_address"))
                .deviceFingerprint((String) row.get("device_id"))
                .isActive((Boolean) row.get("is_active"))
                .isSuspicious((Boolean) row.get("is_suspicious"))
                .deviceTrusted((Boolean) row.get("device_trusted"))
                .createdAt(((java.sql.Timestamp) row.get("created_at")).toLocalDateTime())
                .expiresAt(((java.sql.Timestamp) row.get("expires_at")).toLocalDateTime())
                .lastActivity(((java.sql.Timestamp) row.get("last_activity")).toLocalDateTime())
                .build();
    }
    
    /**
     * Session information data class
     */
    @lombok.Builder
    @lombok.Data
    public static class SessionInfo {
        private String sessionId;
        private String refreshToken;
        private Long userId;
        private String userEmail;
        private String userName;
        private String userRole;
        private String subdomain;
        private String ipAddress;
        private String deviceFingerprint;
        private DeviceInfo deviceInfo;
        private boolean isActive;
        private boolean isSuspicious;
        private boolean deviceTrusted;
        private LocalDateTime createdAt;
        private LocalDateTime expiresAt;
        private LocalDateTime lastActivity;
    }
    
    /**
     * Device information data class
     */
    @lombok.AllArgsConstructor
    @lombok.Data
    public static class DeviceInfo {
        private String deviceType;
        private String browser;
        private String operatingSystem;
    }
}