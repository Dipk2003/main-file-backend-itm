package com.itech.itech_backend.service;

import com.itech.itech_backend.config.SubdomainProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.regex.Pattern;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubdomainService {

    private final SubdomainProperties subdomainProperties;
    
    // Pattern for valid subdomain names
    private static final Pattern SUBDOMAIN_PATTERN = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");
    
    // Role-to-subdomain mapping as per enterprise architecture
    private static final Map<String, Set<String>> ROLE_SUBDOMAIN_ACCESS = Map.of(
        "vendor.example.com", Set.of("ROLE_VENDOR", "ROLE_SUPPLIER", "VENDOR", "SUPPLIER"),
        "user.example.com", Set.of("ROLE_USER", "ROLE_BUYER", "USER", "BUYER"),
        "portal.example.com", Set.of("ROLE_EMPLOYEE", "ROLE_HR", "ROLE_SUPPORT", "ROLE_DATA_ENTRY", "HR_MANAGER", "SUPPORT_AGENT"),
        "admin.example.com", Set.of("ROLE_ADMIN", "ROLE_SUPER_ADMIN", "ADMIN", "SUPER_ADMIN")
    );
    
    // Development subdomain mapping
    private static final Map<String, Set<String>> DEV_ROLE_SUBDOMAIN_ACCESS = Map.of(
        "vendor", Set.of("ROLE_VENDOR", "ROLE_SUPPLIER", "VENDOR", "SUPPLIER"),
        "user", Set.of("ROLE_USER", "ROLE_BUYER", "USER", "BUYER"),
        "portal", Set.of("ROLE_EMPLOYEE", "ROLE_HR", "ROLE_SUPPORT", "ROLE_DATA_ENTRY", "HR_MANAGER", "SUPPORT_AGENT"),
        "admin", Set.of("ROLE_ADMIN", "ROLE_SUPER_ADMIN", "ADMIN", "SUPER_ADMIN")
    );
    
    /**
     * Extract subdomain from HTTP request
     */
    public Optional<String> extractSubdomain(HttpServletRequest request) {
        String host = getHostFromRequest(request);
        
        if (!StringUtils.hasText(host)) {
            return Optional.empty();
        }
        
        // Handle localhost for development
        if (host.startsWith("localhost") || host.startsWith("127.0.0.1")) {
            return extractDevSubdomain(host);
        }
        
        return extractProdSubdomain(host);
    }
    
    /**
     * Extract subdomain from development environment
     */
    private Optional<String> extractDevSubdomain(String host) {
        // For development, we can use different approaches:
        // 1. vendor.localhost:3000
        // 2. localhost:3000/vendor (handled by frontend routing)
        // 3. vendor-localhost:3000
        
        if (host.contains(".localhost")) {
            String[] parts = host.split("\\.");
            if (parts.length >= 2 && !parts[0].equals("www")) {
                String subdomain = parts[0].toLowerCase();
                log.debug("🔍 Dev subdomain extracted: {}", subdomain);
                return Optional.of(subdomain);
            }
        }
        
        return Optional.empty();
    }
    
    /**
     * Extract subdomain from production environment
     */
    private Optional<String> extractProdSubdomain(String host) {
        String baseDomain = subdomainProperties.getBaseDomain();
        
        if (host.endsWith("." + baseDomain)) {
            String potentialSubdomain = host.substring(0, host.length() - baseDomain.length() - 1);
            
            // Handle multi-level subdomains (take the first part)
            if (potentialSubdomain.contains(".")) {
                potentialSubdomain = potentialSubdomain.substring(0, potentialSubdomain.indexOf("."));
            }
            
            potentialSubdomain = potentialSubdomain.toLowerCase();
            
            // Skip www and empty subdomains
            if (!potentialSubdomain.equals("www") && !potentialSubdomain.isEmpty()) {
                log.debug("🔍 Prod subdomain extracted: {}", potentialSubdomain);
                return Optional.of(potentialSubdomain);
            }
        }
        
        return Optional.empty();
    }
    
    /**
     * Get host from request, considering proxy headers
     */
    private String getHostFromRequest(HttpServletRequest request) {
        // Check for forwarded host (when behind proxy/load balancer)
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        if (StringUtils.hasText(forwardedHost)) {
            // Take the first host if multiple
            return forwardedHost.split(",")[0].trim();
        }
        
        // Check for original host
        String originalHost = request.getHeader("X-Original-Host");
        if (StringUtils.hasText(originalHost)) {
            return originalHost.trim();
        }
        
        // Fallback to standard Host header
        return request.getHeader("Host");
    }
    
    /**
     * Validate if subdomain is allowed
     */
    public boolean isValidSubdomain(String subdomain) {
        if (!StringUtils.hasText(subdomain)) {
            return false;
        }
        
        subdomain = subdomain.toLowerCase();
        
        // Check if subdomain matches pattern
        if (!SUBDOMAIN_PATTERN.matcher(subdomain).matches()) {
            log.warn("⚠️ Invalid subdomain pattern: {}", subdomain);
            return false;
        }
        
        // Check if subdomain is reserved
        if (subdomainProperties.getReservedSubdomains().contains(subdomain)) {
            log.warn("⚠️ Reserved subdomain attempted: {}", subdomain);
            return false;
        }
        
        return true;
    }
    
    /**
     * Get subdomain configuration
     */
    public Optional<SubdomainProperties.SubdomainConfig> getSubdomainConfig(String subdomain) {
        if (!StringUtils.hasText(subdomain)) {
            return Optional.empty();
        }
        
        return Optional.ofNullable(subdomainProperties.getSubdomains().get(subdomain.toLowerCase()));
    }
    
    /**
     * Check if subdomain routing is enabled
     */
    public boolean isSubdomainRoutingEnabled() {
        return subdomainProperties.isEnabled();
    }
    
    /**
     * Generate CORS origins for subdomain
     */
    public String[] generateCorsOrigins(String subdomain) {
        if (!StringUtils.hasText(subdomain)) {
            return new String[]{"http://localhost:3000", "https://" + subdomainProperties.getBaseDomain()};
        }
        
        String baseDomain = subdomainProperties.getBaseDomain();
        String devDomain = subdomainProperties.getDevDomain();
        
        return new String[]{
            "http://" + subdomain + ".localhost:3000",
            "https://" + subdomain + ".localhost:3000", 
            "http://" + subdomain + "." + baseDomain,
            "https://" + subdomain + "." + baseDomain,
            "http://localhost:3000",
            "https://" + baseDomain
        };
    }
    
    /**
     * Get subdomain context information
     */
    public SubdomainContext getSubdomainContext(HttpServletRequest request) {
        Optional<String> subdomain = extractSubdomain(request);
        
        SubdomainContext context = new SubdomainContext();
        context.setSubdomain(subdomain.orElse(null));
        context.setHasSubdomain(subdomain.isPresent());
        context.setValid(subdomain.map(this::isValidSubdomain).orElse(false));
        context.setHost(getHostFromRequest(request));
        context.setConfig(subdomain.flatMap(this::getSubdomainConfig).orElse(null));
        
        log.debug("🌐 Subdomain context: {}", context);
        
        return context;
    }
    
    /**
     * Get enhanced subdomain context with role validation (Enterprise Security)
     */
    public SubdomainContext getEnhancedSubdomainContext(HttpServletRequest request, String userRole) {
        Optional<String> subdomain = extractSubdomain(request);
        
        SubdomainContext context = new SubdomainContext();
        context.setSubdomain(subdomain.orElse(null));
        context.setHasSubdomain(subdomain.isPresent());
        context.setValid(subdomain.map(this::isValidSubdomain).orElse(false));
        context.setHost(getHostFromRequest(request));
        context.setConfig(subdomain.flatMap(this::getSubdomainConfig).orElse(null));
        context.setUserRole(userRole);
        
        // Validate role access
        if (subdomain.isPresent() && StringUtils.hasText(userRole)) {
            context.setRoleAccessValid(validateRoleAccess(subdomain.get(), userRole, request));
            
            // Check enhanced security requirements
            context.setRequiresEnhancedSecurity(requiresEnhancedSecurity(subdomain.get()));
            
            // Check admin time restrictions
            if (context.isRequiresEnhancedSecurity() && userRole.toUpperCase().contains("ADMIN")) {
                context.setAdminAccessTimeAllowed(isAdminAccessTimeAllowed());
            }
            
            // Generate appropriate redirect URL if access is denied
            if (!context.isRoleAccessValid()) {
                context.setRedirectUrl(generateRedirectUrl(userRole, request));
            }
        }
        
        log.info("🌐 Enhanced subdomain context: Subdomain={}, Role={}, Access={}, Security={}", 
            context.getSubdomain(), context.getUserRole(), context.isRoleAccessValid(), context.isRequiresEnhancedSecurity());
        
        return context;
    }
    
    /**
     * Validate user role access to subdomain (Enterprise Security)
     */
    public boolean validateRoleAccess(String subdomain, String userRole, HttpServletRequest request) {
        if (!StringUtils.hasText(subdomain) || !StringUtils.hasText(userRole)) {
            log.warn("🚫 Role access validation failed - missing subdomain or role");
            return false;
        }
        
        String host = getHostFromRequest(request);
        boolean isDevelopment = host != null && (host.startsWith("localhost") || host.startsWith("127.0.0.1"));
        
        Set<String> allowedRoles;
        if (isDevelopment) {
            allowedRoles = DEV_ROLE_SUBDOMAIN_ACCESS.get(subdomain.toLowerCase());
        } else {
            allowedRoles = ROLE_SUBDOMAIN_ACCESS.get(host.toLowerCase());
        }
        
        if (allowedRoles == null) {
            log.warn("🚫 No access rules defined for subdomain: {}", subdomain);
            return false;
        }
        
        boolean hasAccess = allowedRoles.contains(userRole.toUpperCase());
        
        if (!hasAccess) {
            log.warn("🚫 Access denied for role '{}' to subdomain '{}'. Allowed roles: {}", 
                userRole, subdomain, allowedRoles);
            
            // Log security event for audit
            logSecurityEvent("SUBDOMAIN_ACCESS_DENIED", subdomain, userRole, request);
        } else {
            log.info("✅ Access granted for role '{}' to subdomain '{}'", userRole, subdomain);
        }
        
        return hasAccess;
    }
    
    /**
     * Get appropriate subdomain for user role (Auto-redirect logic)
     */
    public String getSubdomainForRole(String userRole, boolean isDevelopment) {
        if (!StringUtils.hasText(userRole)) {
            return isDevelopment ? "user" : "user.example.com";
        }
        
        String role = userRole.toUpperCase();
        
        // Check role and return appropriate subdomain
        if (role.contains("VENDOR") || role.contains("SUPPLIER")) {
            return isDevelopment ? "vendor" : "vendor.example.com";
        } else if (role.contains("ADMIN")) {
            return isDevelopment ? "admin" : "admin.example.com";
        } else if (role.contains("HR") || role.contains("SUPPORT") || role.contains("DATA_ENTRY") || role.contains("EMPLOYEE")) {
            return isDevelopment ? "portal" : "portal.example.com";
        } else {
            // Default to user subdomain for USER, BUYER, or unknown roles
            return isDevelopment ? "user" : "user.example.com";
        }
    }
    
    /**
     * Check if subdomain requires enhanced security (Admin/Portal)
     */
    public boolean requiresEnhancedSecurity(String subdomain) {
        if (!StringUtils.hasText(subdomain)) {
            return false;
        }
        
        String normalizedSubdomain = subdomain.toLowerCase();
        return normalizedSubdomain.equals("admin") || 
               normalizedSubdomain.equals("portal") ||
               normalizedSubdomain.contains("admin.example.com") ||
               normalizedSubdomain.contains("portal.example.com");
    }
    
    /**
     * Check if current time allows admin access (Business hours restriction)
     */
    public boolean isAdminAccessTimeAllowed() {
        LocalTime now = LocalTime.now();
        LocalTime start = LocalTime.of(8, 0);  // 8 AM
        LocalTime end = LocalTime.of(20, 0);   // 8 PM
        
        boolean withinHours = now.isAfter(start) && now.isBefore(end);
        
        if (!withinHours) {
            log.warn("🕐 Admin access attempted outside business hours: {}", now);
        }
        
        return withinHours;
    }
    
    /**
     * Log security events for audit trail
     */
    private void logSecurityEvent(String eventType, String subdomain, String userRole, HttpServletRequest request) {
        String clientIp = getClientIpAddress(request);
        String userAgent = request.getHeader("User-Agent");
        
        log.warn("🔒 SECURITY EVENT: {} | Subdomain: {} | Role: {} | IP: {} | UserAgent: {}", 
            eventType, subdomain, userRole, clientIp, userAgent);
        
        // TODO: In production, send this to security monitoring system
        // securityMonitoringService.logEvent(eventType, subdomain, userRole, clientIp, userAgent);
    }
    
    /**
     * Get client IP address considering proxy headers
     */
    private String getClientIpAddress(HttpServletRequest request) {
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
    
    /**
     * Generate redirect URL for role-based routing
     */
    public String generateRedirectUrl(String userRole, HttpServletRequest request) {
        String host = getHostFromRequest(request);
        boolean isDevelopment = host != null && (host.startsWith("localhost") || host.startsWith("127.0.0.1"));
        
        String targetSubdomain = getSubdomainForRole(userRole, isDevelopment);
        
        if (isDevelopment) {
            return String.format("http://%s.localhost:3000", targetSubdomain);
        } else {
            return String.format("https://%s", targetSubdomain);
        }
    }
    
    /**
     * Context information for current subdomain
     */
    public static class SubdomainContext {
        private String subdomain;
        private boolean hasSubdomain;
        private boolean valid;
        private String host;
        private SubdomainProperties.SubdomainConfig config;
        private boolean roleAccessValid;
        private String userRole;
        private boolean requiresEnhancedSecurity;
        private boolean adminAccessTimeAllowed;
        private String redirectUrl;
        
        // Getters and setters
        public String getSubdomain() { return subdomain; }
        public void setSubdomain(String subdomain) { this.subdomain = subdomain; }
        
        public boolean isHasSubdomain() { return hasSubdomain; }
        public void setHasSubdomain(boolean hasSubdomain) { this.hasSubdomain = hasSubdomain; }
        
        public boolean isValid() { return valid; }
        public void setValid(boolean valid) { this.valid = valid; }
        
        public String getHost() { return host; }
        public void setHost(String host) { this.host = host; }
        
        public SubdomainProperties.SubdomainConfig getConfig() { return config; }
        public void setConfig(SubdomainProperties.SubdomainConfig config) { this.config = config; }
        
        public boolean isRoleAccessValid() { return roleAccessValid; }
        public void setRoleAccessValid(boolean roleAccessValid) { this.roleAccessValid = roleAccessValid; }
        
        public String getUserRole() { return userRole; }
        public void setUserRole(String userRole) { this.userRole = userRole; }
        
        public boolean isRequiresEnhancedSecurity() { return requiresEnhancedSecurity; }
        public void setRequiresEnhancedSecurity(boolean requiresEnhancedSecurity) { this.requiresEnhancedSecurity = requiresEnhancedSecurity; }
        
        public boolean isAdminAccessTimeAllowed() { return adminAccessTimeAllowed; }
        public void setAdminAccessTimeAllowed(boolean adminAccessTimeAllowed) { this.adminAccessTimeAllowed = adminAccessTimeAllowed; }
        
        public String getRedirectUrl() { return redirectUrl; }
        public void setRedirectUrl(String redirectUrl) { this.redirectUrl = redirectUrl; }
        
        @Override
        public String toString() {
            return "SubdomainContext{" +
                "subdomain='" + subdomain + '\'' +
                ", hasSubdomain=" + hasSubdomain +
                ", valid=" + valid +
                ", host='" + host + '\'' +
                '}';
        }
    }
}
