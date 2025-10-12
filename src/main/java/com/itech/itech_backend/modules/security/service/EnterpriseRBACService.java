package com.itech.itech_backend.modules.security.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;

import java.time.Instant;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Enterprise Role-Based Access Control Service
 * - Hierarchical role management
 * - Dynamic permission assignment
 * - Time-based access restrictions
 * - Subdomain-based access control
 * - Resource-level permissions
 * - Audit logging for all access control changes
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseRBACService {

    private final JdbcTemplate jdbcTemplate;
    private final EnterpriseMFAService mfaService;

    // Role hierarchy levels (higher number = higher privilege)
    private static final Map<String, Integer> ROLE_HIERARCHY = Map.of(
        "SUPER_ADMIN", 100,
        "ADMIN", 90,
        "HR_MANAGER", 80,
        "HR_EMPLOYEE", 70,
        "MANAGER", 60,
        "EMPLOYEE", 50,
        "VENDOR", 40,
        "USER", 30,
        "GUEST", 10
    );

    // Time restrictions for high-privilege roles
    private static final Map<String, TimeRestriction> TIME_RESTRICTIONS = Map.of(
        "SUPER_ADMIN", new TimeRestriction(LocalTime.of(6, 0), LocalTime.of(22, 0)),
        "ADMIN", new TimeRestriction(LocalTime.of(7, 0), LocalTime.of(21, 0)),
        "HR_MANAGER", new TimeRestriction(LocalTime.of(8, 0), LocalTime.of(20, 0))
    );

    /**
     * Check if user has specific permission
     */
    @Cacheable(value = "user-permissions", key = "#userId + '-' + #permission")
    public boolean hasPermission(Long userId, String permission) {
        try {
            // Get user roles and permissions
            Set<String> userRoles = getUserRoles(userId);
            Set<String> userPermissions = getUserPermissions(userId);
            
            // Direct permission check
            if (userPermissions.contains(permission)) {
                return true;
            }
            
            // Role-based permission check
            return userRoles.stream()
                    .anyMatch(role -> getRolePermissions(role).contains(permission));
                    
        } catch (Exception e) {
            log.error("Failed to check permission {} for user {}: {}", permission, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Check if user has permission on specific resource
     */
    @Cacheable(value = "resource-permissions", key = "#userId + '-' + #resource + '-' + #permission")
    public boolean hasResourcePermission(Long userId, String resource, String permission) {
        try {
            // Check basic permission first
            if (!hasPermission(userId, permission)) {
                return false;
            }
            
            // Check resource-specific permissions
            String sql = """
                SELECT COUNT(*) FROM user_resource_permissions 
                WHERE user_id = ? AND resource_type = ? AND permission = ? AND status = 'ACTIVE'
                """;
            
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId, resource, permission);
            
            return count != null && count > 0;
            
        } catch (Exception e) {
            log.error("Failed to check resource permission {} on {} for user {}: {}", 
                     permission, resource, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Check if user can access subdomain
     */
    @Cacheable(value = "subdomain-access", key = "#userId + '-' + #subdomain")
    public boolean canAccessSubdomain(Long userId, String subdomain) {
        try {
            Set<String> userRoles = getUserRoles(userId);
            
            // Check subdomain access rules
            for (String role : userRoles) {
                if (isSubdomainAllowedForRole(subdomain, role)) {
                    // Additional checks for high-security subdomains
                    if (isHighSecuritySubdomain(subdomain)) {
                        return performHighSecurityChecks(userId, role, subdomain);
                    }
                    return true;
                }
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Failed to check subdomain access {} for user {}: {}", subdomain, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Get user roles
     */
    @Cacheable(value = "user-roles", key = "#userId")
    public Set<String> getUserRoles(Long userId) {
        try {
            String sql = """
                SELECT r.role_name 
                FROM user_roles ur
                JOIN roles r ON ur.role_id = r.id
                WHERE ur.user_id = ? AND ur.status = 'ACTIVE'
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            
            return results.stream()
                    .map(row -> (String) row.get("role_name"))
                    .collect(Collectors.toSet());
                    
        } catch (Exception e) {
            log.error("Failed to get roles for user {}: {}", userId, e.getMessage());
            return new HashSet<>();
        }
    }

    /**
     * Get user permissions (direct and role-based)
     */
    @Cacheable(value = "user-all-permissions", key = "#userId")
    public Set<String> getUserPermissions(Long userId) {
        try {
            Set<String> permissions = new HashSet<>();
            
            // Get direct permissions
            String directSql = """
                SELECT p.permission_name 
                FROM user_permissions up
                JOIN permissions p ON up.permission_id = p.id
                WHERE up.user_id = ? AND up.status = 'ACTIVE'
                """;
            
            List<Map<String, Object>> directResults = jdbcTemplate.queryForList(directSql, userId);
            permissions.addAll(directResults.stream()
                    .map(row -> (String) row.get("permission_name"))
                    .collect(Collectors.toSet()));
            
            // Get role-based permissions
            Set<String> roles = getUserRoles(userId);
            for (String role : roles) {
                permissions.addAll(getRolePermissions(role));
            }
            
            return permissions;
            
        } catch (Exception e) {
            log.error("Failed to get permissions for user {}: {}", userId, e.getMessage());
            return new HashSet<>();
        }
    }

    /**
     * Get permissions for a role
     */
    @Cacheable(value = "role-permissions", key = "#roleName")
    public Set<String> getRolePermissions(String roleName) {
        try {
            String sql = """
                SELECT p.permission_name 
                FROM role_permissions rp
                JOIN permissions p ON rp.permission_id = p.id
                JOIN roles r ON rp.role_id = r.id
                WHERE r.role_name = ? AND rp.status = 'ACTIVE'
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, roleName);
            
            return results.stream()
                    .map(row -> (String) row.get("permission_name"))
                    .collect(Collectors.toSet());
                    
        } catch (Exception e) {
            log.error("Failed to get permissions for role {}: {}", roleName, e.getMessage());
            return new HashSet<>();
        }
    }

    /**
     * Assign role to user
     */
    @Transactional
    @CacheEvict(value = {"user-roles", "user-permissions", "user-all-permissions"}, key = "#userId")
    public boolean assignRole(Long userId, String roleName, Long assignedBy) {
        try {
            // Validate role exists
            if (!roleExists(roleName)) {
                log.warn("Attempted to assign non-existent role {} to user {}", roleName, userId);
                return false;
            }
            
            // Check if user already has this role
            if (userHasRole(userId, roleName)) {
                log.info("User {} already has role {}", userId, roleName);
                return true;
            }
            
            // Get role ID
            Long roleId = getRoleId(roleName);
            if (roleId == null) {
                return false;
            }
            
            // Assign role
            String sql = """
                INSERT INTO user_roles (id, user_id, role_id, assigned_by, assigned_at, status)
                VALUES (?, ?, ?, ?, ?, 'ACTIVE')
                """;
            
            jdbcTemplate.update(sql, 
                UUID.randomUUID().toString(),
                userId, 
                roleId, 
                assignedBy, 
                Instant.now()
            );
            
            // Log the assignment
            logSecurityEvent("ROLE_ASSIGNED", assignedBy, 
                String.format("Role %s assigned to user %d", roleName, userId));
            
            log.info("Role {} assigned to user {} by user {}", roleName, userId, assignedBy);
            return true;
            
        } catch (Exception e) {
            log.error("Failed to assign role {} to user {}: {}", roleName, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Revoke role from user
     */
    @Transactional
    @CacheEvict(value = {"user-roles", "user-permissions", "user-all-permissions"}, key = "#userId")
    public boolean revokeRole(Long userId, String roleName, Long revokedBy) {
        try {
            if (!userHasRole(userId, roleName)) {
                log.info("User {} does not have role {} to revoke", userId, roleName);
                return true;
            }
            
            String sql = """
                UPDATE user_roles 
                SET status = 'REVOKED', revoked_by = ?, revoked_at = ?
                WHERE user_id = ? AND role_id = (
                    SELECT id FROM roles WHERE role_name = ?
                ) AND status = 'ACTIVE'
                """;
            
            int updated = jdbcTemplate.update(sql, revokedBy, Instant.now(), userId, roleName);
            
            if (updated > 0) {
                logSecurityEvent("ROLE_REVOKED", revokedBy,
                    String.format("Role %s revoked from user %d", roleName, userId));
                
                log.info("Role {} revoked from user {} by user {}", roleName, userId, revokedBy);
                return true;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Failed to revoke role {} from user {}: {}", roleName, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Grant direct permission to user
     */
    @Transactional
    @CacheEvict(value = {"user-permissions", "user-all-permissions"}, key = "#userId")
    public boolean grantPermission(Long userId, String permissionName, Long grantedBy, 
                                  String resourceType, String resourceId) {
        try {
            // Validate permission exists
            if (!permissionExists(permissionName)) {
                log.warn("Attempted to grant non-existent permission {} to user {}", permissionName, userId);
                return false;
            }
            
            Long permissionId = getPermissionId(permissionName);
            if (permissionId == null) {
                return false;
            }
            
            // Check if user already has this permission
            if (userHasDirectPermission(userId, permissionName)) {
                log.info("User {} already has permission {}", userId, permissionName);
                return true;
            }
            
            String sql = """
                INSERT INTO user_permissions (
                    id, user_id, permission_id, granted_by, granted_at, status, 
                    resource_type, resource_id
                ) VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                userId,
                permissionId,
                grantedBy,
                Instant.now(),
                resourceType,
                resourceId
            );
            
            logSecurityEvent("PERMISSION_GRANTED", grantedBy,
                String.format("Permission %s granted to user %d on %s:%s", 
                             permissionName, userId, resourceType, resourceId));
            
            log.info("Permission {} granted to user {} by user {}", permissionName, userId, grantedBy);
            return true;
            
        } catch (Exception e) {
            log.error("Failed to grant permission {} to user {}: {}", permissionName, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Check access with comprehensive security validation
     */
    public AccessResult checkAccess(Long userId, String resource, String action, String subdomain) {
        try {
            AccessResult result = new AccessResult();
            result.setUserId(userId);
            result.setResource(resource);
            result.setAction(action);
            result.setSubdomain(subdomain);
            result.setTimestamp(Instant.now());
            
            // 1. Check if user exists and is active
            if (!isUserActive(userId)) {
                result.setAllowed(false);
                result.setReason("User is not active");
                return result;
            }
            
            // 2. Check subdomain access
            if (!canAccessSubdomain(userId, subdomain)) {
                result.setAllowed(false);
                result.setReason("Access denied to subdomain: " + subdomain);
                return result;
            }
            
            // 3. Check time restrictions for high-privilege roles
            Set<String> userRoles = getUserRoles(userId);
            for (String role : userRoles) {
                if (!isWithinTimeRestrictions(role)) {
                    result.setAllowed(false);
                    result.setReason("Access denied due to time restrictions for role: " + role);
                    return result;
                }
            }
            
            // 4. Check MFA requirement for sensitive operations
            if (isSensitiveOperation(action) || isHighSecuritySubdomain(subdomain)) {
                boolean mfaRequired = userRoles.stream().anyMatch(mfaService::isMFARequiredForRole);
                if (mfaRequired && !mfaService.isMFAEnabled(userId)) {
                    result.setAllowed(false);
                    result.setReason("MFA required for this operation");
                    result.setRequiresMFA(true);
                    return result;
                }
            }
            
            // 5. Check resource permission
            if (!hasResourcePermission(userId, resource, action)) {
                result.setAllowed(false);
                result.setReason("Insufficient permissions for action: " + action + " on resource: " + resource);
                return result;
            }
            
            // 6. Check rate limiting for the user
            if (isRateLimited(userId, action)) {
                result.setAllowed(false);
                result.setReason("Rate limit exceeded for action: " + action);
                return result;
            }
            
            // Access granted
            result.setAllowed(true);
            result.setReason("Access granted");
            result.setUserRoles(userRoles);
            
            // Log successful access
            logAccessEvent(userId, resource, action, subdomain, true);
            
            return result;
            
        } catch (Exception e) {
            log.error("Failed to check access for user {} on {}:{} in subdomain {}: {}", 
                     userId, resource, action, subdomain, e.getMessage());
            
            AccessResult result = new AccessResult();
            result.setAllowed(false);
            result.setReason("Internal error during access check");
            return result;
        }
    }

    /**
     * Get user access summary
     */
    public UserAccessSummary getUserAccessSummary(Long userId) {
        try {
            UserAccessSummary summary = new UserAccessSummary();
            summary.setUserId(userId);
            summary.setRoles(getUserRoles(userId));
            summary.setPermissions(getUserPermissions(userId));
            summary.setAccessibleSubdomains(getAccessibleSubdomains(userId));
            summary.setMfaEnabled(mfaService.isMFAEnabled(userId));
            summary.setMfaRequired(summary.getRoles().stream()
                .anyMatch(mfaService::isMFARequiredForRole));
            
            // Get highest role level
            int highestLevel = summary.getRoles().stream()
                .mapToInt(role -> ROLE_HIERARCHY.getOrDefault(role, 0))
                .max()
                .orElse(0);
            summary.setHighestRoleLevel(highestLevel);
            
            return summary;
            
        } catch (Exception e) {
            log.error("Failed to get access summary for user {}: {}", userId, e.getMessage());
            return new UserAccessSummary();
        }
    }
    
    // Helper methods
    
    private boolean isUserActive(Long userId) {
        try {
            String sql = "SELECT COUNT(*) FROM users WHERE id = ? AND status = 'ACTIVE'";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check if user {} is active: {}", userId, e.getMessage());
            return false;
        }
    }
    
    private boolean roleExists(String roleName) {
        try {
            String sql = "SELECT COUNT(*) FROM roles WHERE role_name = ?";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, roleName);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check if role {} exists: {}", roleName, e.getMessage());
            return false;
        }
    }
    
    private boolean permissionExists(String permissionName) {
        try {
            String sql = "SELECT COUNT(*) FROM permissions WHERE permission_name = ?";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, permissionName);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check if permission {} exists: {}", permissionName, e.getMessage());
            return false;
        }
    }
    
    private boolean userHasRole(Long userId, String roleName) {
        try {
            String sql = """
                SELECT COUNT(*) FROM user_roles ur
                JOIN roles r ON ur.role_id = r.id
                WHERE ur.user_id = ? AND r.role_name = ? AND ur.status = 'ACTIVE'
                """;
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId, roleName);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check if user {} has role {}: {}", userId, roleName, e.getMessage());
            return false;
        }
    }
    
    private boolean userHasDirectPermission(Long userId, String permissionName) {
        try {
            String sql = """
                SELECT COUNT(*) FROM user_permissions up
                JOIN permissions p ON up.permission_id = p.id
                WHERE up.user_id = ? AND p.permission_name = ? AND up.status = 'ACTIVE'
                """;
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId, permissionName);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check if user {} has permission {}: {}", userId, permissionName, e.getMessage());
            return false;
        }
    }
    
    private Long getRoleId(String roleName) {
        try {
            String sql = "SELECT id FROM roles WHERE role_name = ?";
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, roleName);
            if (!results.isEmpty()) {
                return ((Number) results.get(0).get("id")).longValue();
            }
            return null;
        } catch (Exception e) {
            log.error("Failed to get role ID for {}: {}", roleName, e.getMessage());
            return null;
        }
    }
    
    private Long getPermissionId(String permissionName) {
        try {
            String sql = "SELECT id FROM permissions WHERE permission_name = ?";
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, permissionName);
            if (!results.isEmpty()) {
                return ((Number) results.get(0).get("id")).longValue();
            }
            return null;
        } catch (Exception e) {
            log.error("Failed to get permission ID for {}: {}", permissionName, e.getMessage());
            return null;
        }
    }
    
    private boolean isSubdomainAllowedForRole(String subdomain, String role) {
        // Define subdomain access rules
        Map<String, Set<String>> subdomainRoles = Map.of(
            "admin", Set.of("SUPER_ADMIN", "ADMIN"),
            "portal", Set.of("SUPER_ADMIN", "ADMIN", "HR_MANAGER"),
            "hr", Set.of("SUPER_ADMIN", "ADMIN", "HR_MANAGER", "HR_EMPLOYEE"),
            "manager", Set.of("SUPER_ADMIN", "ADMIN", "HR_MANAGER", "MANAGER"),
            "vendor", Set.of("SUPER_ADMIN", "ADMIN", "VENDOR", "MANAGER"),
            "user", Set.of("SUPER_ADMIN", "ADMIN", "HR_MANAGER", "HR_EMPLOYEE", "MANAGER", "EMPLOYEE", "USER"),
            "www", Set.of("SUPER_ADMIN", "ADMIN", "HR_MANAGER", "HR_EMPLOYEE", "MANAGER", "EMPLOYEE", "USER", "VENDOR", "GUEST")
        );
        
        return subdomainRoles.getOrDefault(subdomain, Set.of()).contains(role);
    }
    
    private boolean isHighSecuritySubdomain(String subdomain) {
        return Set.of("admin", "portal").contains(subdomain);
    }
    
    private boolean performHighSecurityChecks(Long userId, String role, String subdomain) {
        try {
            // Check MFA for high-security subdomains
            if (mfaService.isMFARequiredForRole(role) && !mfaService.isMFAEnabled(userId)) {
                log.warn("MFA required for user {} to access high-security subdomain {}", userId, subdomain);
                return false;
            }
            
            // Check time restrictions
            if (!isWithinTimeRestrictions(role)) {
                log.warn("Time restriction violation for user {} with role {} accessing {}", userId, role, subdomain);
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            log.error("Failed high security checks for user {} on subdomain {}: {}", userId, subdomain, e.getMessage());
            return false;
        }
    }
    
    private boolean isWithinTimeRestrictions(String role) {
        TimeRestriction restriction = TIME_RESTRICTIONS.get(role);
        if (restriction == null) {
            return true; // No time restrictions for this role
        }
        
        LocalTime now = LocalTime.now();
        return !now.isBefore(restriction.startTime) && !now.isAfter(restriction.endTime);
    }
    
    private boolean isSensitiveOperation(String action) {
        Set<String> sensitiveActions = Set.of(
            "DELETE", "MODIFY_PERMISSIONS", "ASSIGN_ROLE", "REVOKE_ROLE",
            "VIEW_SENSITIVE_DATA", "EXPORT_DATA", "ADMIN_ACCESS"
        );
        return sensitiveActions.contains(action.toUpperCase());
    }
    
    private boolean isRateLimited(Long userId, String action) {
        // Simple rate limiting check - implement more sophisticated logic as needed
        try {
            String sql = """
                SELECT COUNT(*) FROM access_logs 
                WHERE user_id = ? AND action = ? AND occurred_at > ?
                """;
            
            Instant oneHourAgo = Instant.now().minusSeconds(3600);
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId, action, oneHourAgo);
            
            // Allow max 100 actions per hour per user
            return count != null && count > 100;
            
        } catch (Exception e) {
            log.error("Failed to check rate limiting for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
    
    private Set<String> getAccessibleSubdomains(Long userId) {
        Set<String> roles = getUserRoles(userId);
        Set<String> subdomains = new HashSet<>();
        
        for (String role : roles) {
            if (isSubdomainAllowedForRole("admin", role)) subdomains.add("admin");
            if (isSubdomainAllowedForRole("portal", role)) subdomains.add("portal");
            if (isSubdomainAllowedForRole("hr", role)) subdomains.add("hr");
            if (isSubdomainAllowedForRole("manager", role)) subdomains.add("manager");
            if (isSubdomainAllowedForRole("vendor", role)) subdomains.add("vendor");
            if (isSubdomainAllowedForRole("user", role)) subdomains.add("user");
            if (isSubdomainAllowedForRole("www", role)) subdomains.add("www");
        }
        
        return subdomains;
    }
    
    private void logSecurityEvent(String eventType, Long userId, String description) {
        try {
            String sql = """
                INSERT INTO security_events (
                    id, event_type, severity, user_id, title, description, occurred_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                eventType,
                "MEDIUM",
                userId,
                "RBAC Security Event",
                description,
                Instant.now()
            );
            
        } catch (Exception e) {
            log.debug("Failed to log security event: {}", e.getMessage());
        }
    }
    
    private void logAccessEvent(Long userId, String resource, String action, String subdomain, boolean allowed) {
        try {
            String sql = """
                INSERT INTO access_logs (
                    id, user_id, resource, action, subdomain, allowed, occurred_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                userId,
                resource,
                action,
                subdomain,
                allowed,
                Instant.now()
            );
            
        } catch (Exception e) {
            log.debug("Failed to log access event: {}", e.getMessage());
        }
    }
    
    // Data classes
    
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AccessResult {
        private Long userId;
        private String resource;
        private String action;
        private String subdomain;
        private boolean allowed;
        private String reason;
        private boolean requiresMFA;
        private Set<String> userRoles;
        private Instant timestamp;
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class UserAccessSummary {
        private Long userId;
        private Set<String> roles;
        private Set<String> permissions;
        private Set<String> accessibleSubdomains;
        private boolean mfaEnabled;
        private boolean mfaRequired;
        private int highestRoleLevel;
    }
    
    private static class TimeRestriction {
        final LocalTime startTime;
        final LocalTime endTime;
        
        TimeRestriction(LocalTime startTime, LocalTime endTime) {
            this.startTime = startTime;
            this.endTime = endTime;
        }
    }
}