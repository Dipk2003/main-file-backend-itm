package com.itech.itech_backend.modules.security.controller;

import com.itech.itech_backend.modules.security.service.EnterpriseRBACService;
import com.itech.itech_backend.modules.security.service.EnterpriseRBACService.AccessResult;
import com.itech.itech_backend.modules.security.service.EnterpriseRBACService.UserAccessSummary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Enterprise Role-Based Access Control REST Controller
 * Handles role assignment, permission management, and access control
 */
@RestController
@RequestMapping("/api/security/rbac")
@RequiredArgsConstructor
@Slf4j
public class EnterpriseRBACController {

    private final EnterpriseRBACService rbacService;

    /**
     * Check if current user has specific permission
     */
    @GetMapping("/permission/{permission}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> hasPermission(@PathVariable String permission) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            boolean hasPermission = rbacService.hasPermission(userId, permission);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", userId);
            response.put("permission", permission);
            response.put("hasPermission", hasPermission);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to check permission", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check permission");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Check if current user has permission on specific resource
     */
    @GetMapping("/resource-permission")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> hasResourcePermission(
            @RequestParam String resource,
            @RequestParam String permission) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            boolean hasPermission = rbacService.hasResourcePermission(userId, resource, permission);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", userId);
            response.put("resource", resource);
            response.put("permission", permission);
            response.put("hasPermission", hasPermission);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to check resource permission", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check resource permission");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Check comprehensive access for resource and action
     */
    @PostMapping("/check-access")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> checkAccess(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            String resource = request.get("resource");
            String action = request.get("action");
            String subdomain = extractSubdomain(httpRequest);
            
            if (resource == null || action == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Resource and action are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            AccessResult result = rbacService.checkAccess(userId, resource, action, subdomain);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("allowed", result.isAllowed());
            response.put("reason", result.getReason());
            response.put("requiresMFA", result.isRequiresMFA());
            response.put("userRoles", result.getUserRoles());
            response.put("timestamp", result.getTimestamp());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to check access", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check access");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get current user's access summary
     */
    @GetMapping("/access-summary")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> getAccessSummary() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            UserAccessSummary summary = rbacService.getUserAccessSummary(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", summary.getUserId());
            response.put("roles", summary.getRoles());
            response.put("permissions", summary.getPermissions());
            response.put("accessibleSubdomains", summary.getAccessibleSubdomains());
            response.put("mfaEnabled", summary.isMfaEnabled());
            response.put("mfaRequired", summary.isMfaRequired());
            response.put("highestRoleLevel", summary.getHighestRoleLevel());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get access summary", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get access summary");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get user roles
     */
    @GetMapping("/roles")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> getUserRoles() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            Set<String> roles = rbacService.getUserRoles(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", userId);
            response.put("roles", roles);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get user roles", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get user roles");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get user permissions
     */
    @GetMapping("/permissions")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> getUserPermissions() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            Set<String> permissions = rbacService.getUserPermissions(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", userId);
            response.put("permissions", permissions);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get user permissions", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get user permissions");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Check subdomain access
     */
    @GetMapping("/subdomain-access/{subdomain}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> canAccessSubdomain(@PathVariable String subdomain) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            boolean canAccess = rbacService.canAccessSubdomain(userId, subdomain);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", userId);
            response.put("subdomain", subdomain);
            response.put("canAccess", canAccess);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to check subdomain access", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check subdomain access");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    // Admin endpoints for role and permission management

    /**
     * Assign role to user (Admin only)
     */
    @PostMapping("/admin/assign-role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> assignRole(@RequestBody Map<String, Object> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long assignedBy = getUserIdFromAuth(auth);
            
            Long userId = Long.valueOf(request.get("userId").toString());
            String roleName = (String) request.get("roleName");
            
            if (userId == null || roleName == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "User ID and role name are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean assigned = rbacService.assignRole(userId, roleName, assignedBy);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", assigned);
            response.put("message", assigned ? 
                "Role assigned successfully" : 
                "Failed to assign role");
            
            if (assigned) {
                log.info("Role {} assigned to user {} by admin {}", roleName, userId, assignedBy);
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to assign role", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to assign role");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Revoke role from user (Admin only)
     */
    @PostMapping("/admin/revoke-role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> revokeRole(@RequestBody Map<String, Object> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long revokedBy = getUserIdFromAuth(auth);
            
            Long userId = Long.valueOf(request.get("userId").toString());
            String roleName = (String) request.get("roleName");
            
            if (userId == null || roleName == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "User ID and role name are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean revoked = rbacService.revokeRole(userId, roleName, revokedBy);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", revoked);
            response.put("message", revoked ? 
                "Role revoked successfully" : 
                "Failed to revoke role");
            
            if (revoked) {
                log.info("Role {} revoked from user {} by admin {}", roleName, userId, revokedBy);
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to revoke role", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to revoke role");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Grant permission to user (Admin only)
     */
    @PostMapping("/admin/grant-permission")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> grantPermission(@RequestBody Map<String, Object> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long grantedBy = getUserIdFromAuth(auth);
            
            Long userId = Long.valueOf(request.get("userId").toString());
            String permissionName = (String) request.get("permissionName");
            String resourceType = (String) request.get("resourceType");
            String resourceId = (String) request.get("resourceId");
            
            if (userId == null || permissionName == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "User ID and permission name are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean granted = rbacService.grantPermission(userId, permissionName, grantedBy, 
                                                         resourceType, resourceId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", granted);
            response.put("message", granted ? 
                "Permission granted successfully" : 
                "Failed to grant permission");
            
            if (granted) {
                log.info("Permission {} granted to user {} by admin {}", permissionName, userId, grantedBy);
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to grant permission", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to grant permission");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get access summary for any user (Admin only)
     */
    @GetMapping("/admin/access-summary/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getAdminAccessSummary(@PathVariable Long userId) {
        try {
            UserAccessSummary summary = rbacService.getUserAccessSummary(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", summary.getUserId());
            response.put("roles", summary.getRoles());
            response.put("permissions", summary.getPermissions());
            response.put("accessibleSubdomains", summary.getAccessibleSubdomains());
            response.put("mfaEnabled", summary.isMfaEnabled());
            response.put("mfaRequired", summary.isMfaRequired());
            response.put("highestRoleLevel", summary.getHighestRoleLevel());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get admin access summary for user {}", userId, e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get access summary");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get role permissions (Admin only)
     */
    @GetMapping("/admin/role-permissions/{roleName}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getRolePermissions(@PathVariable String roleName) {
        try {
            Set<String> permissions = rbacService.getRolePermissions(roleName);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("roleName", roleName);
            response.put("permissions", permissions);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get role permissions for {}", roleName, e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get role permissions");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Comprehensive access check for admin (Admin only)
     */
    @PostMapping("/admin/check-access")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> adminCheckAccess(@RequestBody Map<String, Object> request) {
        try {
            Long userId = Long.valueOf(request.get("userId").toString());
            String resource = (String) request.get("resource");
            String action = (String) request.get("action");
            String subdomain = (String) request.get("subdomain");
            
            if (userId == null || resource == null || action == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "User ID, resource, and action are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            AccessResult result = rbacService.checkAccess(userId, resource, action, subdomain);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", result.getUserId());
            response.put("resource", result.getResource());
            response.put("action", result.getAction());
            response.put("subdomain", result.getSubdomain());
            response.put("allowed", result.isAllowed());
            response.put("reason", result.getReason());
            response.put("requiresMFA", result.isRequiresMFA());
            response.put("userRoles", result.getUserRoles());
            response.put("timestamp", result.getTimestamp());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed admin access check", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check access");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    // Helper methods
    
    private Long getUserIdFromAuth(Authentication auth) {
        // Extract user ID from authentication context
        // This implementation depends on your authentication setup
        Object principal = auth.getPrincipal();
        
        if (principal instanceof org.springframework.security.core.userdetails.UserDetails) {
            return extractUserIdFromUserDetails((org.springframework.security.core.userdetails.UserDetails) principal);
        }
        
        // Fallback: try to parse username as user ID
        try {
            return Long.parseLong(auth.getName());
        } catch (NumberFormatException e) {
            log.warn("Unable to extract user ID from authentication: {}", auth.getName());
            throw new RuntimeException("Unable to determine user ID");
        }
    }
    
    private Long extractUserIdFromUserDetails(org.springframework.security.core.userdetails.UserDetails userDetails) {
        // This method should be customized based on your UserDetails implementation
        try {
            return Long.parseLong(userDetails.getUsername());
        } catch (NumberFormatException e) {
            log.warn("Unable to extract user ID from UserDetails: {}", userDetails.getUsername());
            throw new RuntimeException("Unable to determine user ID from UserDetails");
        }
    }
    
    private String extractSubdomain(HttpServletRequest request) {
        String serverName = request.getServerName();
        String[] parts = serverName.split("\\.");
        
        if (parts.length > 2) {
            return parts[0]; // First part is the subdomain
        }
        
        return "www"; // Default subdomain
    }
}