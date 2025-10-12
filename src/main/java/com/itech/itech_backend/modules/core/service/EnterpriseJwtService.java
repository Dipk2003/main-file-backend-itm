package com.itech.itech_backend.modules.core.service;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Enterprise JWT Service with enhanced security features
 * - Subdomain-aware token generation
 * - Role-based claims
 * - Security monitoring integration
 * - Token rotation support
 * - Device fingerprinting
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseJwtService {

    @Value("${jwt.secret}")
    private String jwtSecret;
    
    @Value("${jwt.expiration-in-ms:86400000}")
    private long jwtExpirationInMs;
    
    @Value("${jwt.refresh-expiration-in-ms:604800000}")
    private long refreshExpirationInMs;
    
    private static final String ISSUER = "IndianTradeMart-Enterprise";
    private static final String TOKEN_TYPE_CLAIM = "token_type";
    private static final String SUBDOMAIN_CLAIM = "subdomain";
    private static final String ROLE_CLAIM = "role";
    private static final String PERMISSIONS_CLAIM = "permissions";
    private static final String DEVICE_FINGERPRINT_CLAIM = "device_fp";
    private static final String SESSION_ID_CLAIM = "session_id";
    
    /**
     * Generate access token with enterprise security features
     */
    public String generateAccessToken(String email, String role, Long userId, String subdomain, 
                                    String deviceFingerprint, String sessionId, List<String> permissions) {
        
        Map<String, Object> claims = new HashMap<>();
        claims.put(TOKEN_TYPE_CLAIM, "ACCESS");
        claims.put(SUBDOMAIN_CLAIM, subdomain);
        claims.put(ROLE_CLAIM, role);
        claims.put(PERMISSIONS_CLAIM, permissions != null ? permissions : Collections.emptyList());
        claims.put(DEVICE_FINGERPRINT_CLAIM, deviceFingerprint);
        claims.put(SESSION_ID_CLAIM, sessionId);
        
        return createToken(claims, email, userId, jwtExpirationInMs);
    }
    
    /**
     * Generate refresh token
     */
    public String generateRefreshToken(String email, Long userId, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put(TOKEN_TYPE_CLAIM, "REFRESH");
        claims.put(SESSION_ID_CLAIM, sessionId);
        
        return createToken(claims, email, userId, refreshExpirationInMs);
    }
    
    /**
     * Generate admin token with enhanced security
     */
    public String generateAdminToken(String email, String role, Long userId, String subdomain,
                                   String deviceFingerprint, String sessionId, List<String> permissions) {
        
        // Admin tokens have shorter expiration for security
        long adminExpirationTime = 7200000; // 2 hours
        
        Map<String, Object> claims = new HashMap<>();
        claims.put(TOKEN_TYPE_CLAIM, "ADMIN_ACCESS");
        claims.put(SUBDOMAIN_CLAIM, subdomain);
        claims.put(ROLE_CLAIM, role);
        claims.put(PERMISSIONS_CLAIM, permissions != null ? permissions : Collections.emptyList());
        claims.put(DEVICE_FINGERPRINT_CLAIM, deviceFingerprint);
        claims.put(SESSION_ID_CLAIM, sessionId);
        claims.put("security_level", "HIGH");
        claims.put("requires_mfa", true);
        
        return createToken(claims, email, userId, adminExpirationTime);
    }
    
    /**
     * Create JWT token with common logic
     */
    private String createToken(Map<String, Object> claims, String subject, Long userId, long expirationTime) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationTime);
        
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .claim("user_id", userId)
                .setIssuer(ISSUER)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS512)
                .compact();
    }
    
    /**
     * Extract username from JWT token
     */
    public String getUsernameFromToken(String token) {
        return getClaimsFromToken(token).getSubject();
    }
    
    /**
     * Extract user ID from JWT token
     */
    public Long getUserIdFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        Object userIdClaim = claims.get("user_id");
        
        if (userIdClaim instanceof Integer) {
            return ((Integer) userIdClaim).longValue();
        } else if (userIdClaim instanceof Long) {
            return (Long) userIdClaim;
        }
        
        return null;
    }
    
    /**
     * Extract role from JWT token
     */
    public String getRoleFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        return (String) claims.get(ROLE_CLAIM);
    }
    
    /**
     * Extract subdomain from JWT token
     */
    public String getSubdomainFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        return (String) claims.get(SUBDOMAIN_CLAIM);
    }
    
    /**
     * Extract permissions from JWT token
     */
    @SuppressWarnings("unchecked")
    public List<String> getPermissionsFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        Object permissions = claims.get(PERMISSIONS_CLAIM);
        
        if (permissions instanceof List) {
            return (List<String>) permissions;
        }
        
        return Collections.emptyList();
    }
    
    /**
     * Extract session ID from JWT token
     */
    public String getSessionIdFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        return (String) claims.get(SESSION_ID_CLAIM);
    }
    
    /**
     * Extract device fingerprint from JWT token
     */
    public String getDeviceFingerprintFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        return (String) claims.get(DEVICE_FINGERPRINT_CLAIM);
    }
    
    /**
     * Get token type (ACCESS, REFRESH, ADMIN_ACCESS)
     */
    public String getTokenTypeFromToken(String token) {
        Claims claims = getClaimsFromToken(token);
        return (String) claims.get(TOKEN_TYPE_CLAIM);
    }
    
    /**
     * Get expiration date from JWT token
     */
    public Date getExpirationDateFromToken(String token) {
        return getClaimsFromToken(token).getExpiration();
    }
    
    /**
     * Validate JWT token
     */
    public Boolean validateToken(String token, String username) {
        try {
            final String tokenUsername = getUsernameFromToken(token);
            return (tokenUsername.equals(username) && !isTokenExpired(token));
        } catch (Exception e) {
            log.warn("Token validation failed for user {}: {}", username, e.getMessage());
            return false;
        }
    }
    
    /**
     * Validate JWT token with subdomain check
     */
    public Boolean validateTokenWithSubdomain(String token, String username, String expectedSubdomain) {
        try {
            if (!validateToken(token, username)) {
                return false;
            }
            
            String tokenSubdomain = getSubdomainFromToken(token);
            if (expectedSubdomain != null && !expectedSubdomain.equals(tokenSubdomain)) {
                log.warn("Subdomain mismatch: expected {}, found {} for user {}", 
                    expectedSubdomain, tokenSubdomain, username);
                return false;
            }
            
            return true;
        } catch (Exception e) {
            log.error("Token validation with subdomain failed for user {}: {}", username, e.getMessage());
            return false;
        }
    }
    
    /**
     * Validate admin token with enhanced security checks
     */
    public Boolean validateAdminToken(String token, String username, String requiredRole) {
        try {
            if (!validateToken(token, username)) {
                return false;
            }
            
            String tokenRole = getRoleFromToken(token);
            String tokenType = getTokenTypeFromToken(token);
            
            // Check if it's an admin token
            if (!"ADMIN_ACCESS".equals(tokenType)) {
                log.warn("Non-admin token used for admin access by user {}", username);
                return false;
            }
            
            // Check role
            if (requiredRole != null && !requiredRole.equals(tokenRole)) {
                log.warn("Role mismatch for admin access: expected {}, found {} for user {}", 
                    requiredRole, tokenRole, username);
                return false;
            }
            
            return true;
        } catch (Exception e) {
            log.error("Admin token validation failed for user {}: {}", username, e.getMessage());
            return false;
        }
    }
    
    /**
     * Check if token is expired
     */
    public Boolean isTokenExpired(String token) {
        try {
            final Date expiration = getExpirationDateFromToken(token);
            return expiration.before(new Date());
        } catch (Exception e) {
            log.warn("Error checking token expiration: {}", e.getMessage());
            return true; // Consider expired if we can't determine
        }
    }
    
    /**
     * Get remaining time until token expires (in minutes)
     */
    public long getRemainingMinutes(String token) {
        try {
            Date expiration = getExpirationDateFromToken(token);
            long remainingMs = expiration.getTime() - System.currentTimeMillis();
            return Math.max(0, remainingMs / 60000); // Convert to minutes
        } catch (Exception e) {
            return 0;
        }
    }
    
    /**
     * Extract all claims from JWT token
     */
    private Claims getClaimsFromToken(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (ExpiredJwtException e) {
            log.debug("Token expired: {}", e.getMessage());
            throw e;
        } catch (JwtException e) {
            log.warn("Invalid JWT token: {}", e.getMessage());
            throw new IllegalArgumentException("Invalid JWT token", e);
        }
    }
    
    /**
     * Get signing key for JWT
     */
    private SecretKey getSigningKey() {
        byte[] keyBytes = jwtSecret.getBytes();
        return Keys.hmacShaKeyFor(keyBytes);
    }
    
    /**
     * Create comprehensive token info object
     */
    public TokenInfo createTokenInfo(String token) {
        try {
            Claims claims = getClaimsFromToken(token);
            
            return TokenInfo.builder()
                    .token(token)
                    .username(claims.getSubject())
                    .userId(getUserIdFromToken(token))
                    .role(getRoleFromToken(token))
                    .subdomain(getSubdomainFromToken(token))
                    .permissions(getPermissionsFromToken(token))
                    .sessionId(getSessionIdFromToken(token))
                    .deviceFingerprint(getDeviceFingerprintFromToken(token))
                    .tokenType(getTokenTypeFromToken(token))
                    .issuedAt(claims.getIssuedAt())
                    .expiresAt(claims.getExpiration())
                    .remainingMinutes(getRemainingMinutes(token))
                    .isValid(!isTokenExpired(token))
                    .build();
        } catch (Exception e) {
            log.error("Error creating token info: {}", e.getMessage());
            return null;
        }
    }
    
    /**
     * Token information data class
     */
    @lombok.Builder
    @lombok.Data
    public static class TokenInfo {
        private String token;
        private String username;
        private Long userId;
        private String role;
        private String subdomain;
        private List<String> permissions;
        private String sessionId;
        private String deviceFingerprint;
        private String tokenType;
        private Date issuedAt;
        private Date expiresAt;
        private long remainingMinutes;
        private boolean isValid;
    }
}