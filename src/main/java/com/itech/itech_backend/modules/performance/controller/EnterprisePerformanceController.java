package com.itech.itech_backend.modules.performance.controller;

import com.itech.itech_backend.modules.performance.service.EnterprisePerformanceService;
import com.itech.itech_backend.modules.performance.service.EnterprisePerformanceService.PerformanceSummary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Enterprise Performance Monitoring REST Controller
 * Provides endpoints for performance metrics, cache management, and system monitoring
 */
@RestController
@RequestMapping("/api/performance")
@RequiredArgsConstructor
@Slf4j
public class EnterprisePerformanceController {

    private final EnterprisePerformanceService performanceService;

    /**
     * Get comprehensive performance summary
     */
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getPerformanceSummary() {
        try {
            PerformanceSummary summary = performanceService.getPerformanceSummary();
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("summary", summary);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get performance summary", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to retrieve performance summary");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get cache statistics
     */
    @GetMapping("/cache/stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getCacheStatistics() {
        try {
            Map<String, EnterprisePerformanceService.CacheStatistics> stats = performanceService.getCacheStatistics();
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("cacheStats", stats);
            response.put("timestamp", System.currentTimeMillis());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get cache statistics", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to retrieve cache statistics");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Warm up cache for specific region
     */
    @PostMapping("/cache/warmup")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> warmupCache(@RequestBody Map<String, Object> request) {
        try {
            String cacheRegion = (String) request.get("cacheRegion");
            @SuppressWarnings("unchecked")
            List<String> keys = (List<String>) request.get("keys");
            
            if (cacheRegion == null || keys == null || keys.isEmpty()) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Cache region and keys are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            // Start cache warmup asynchronously
            performanceService.warmupCache(cacheRegion, keys);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Cache warmup initiated for " + keys.size() + " keys in region " + cacheRegion);
            response.put("cacheRegion", cacheRegion);
            response.put("keyCount", keys.size());
            
            log.info("Cache warmup initiated for region {} with {} keys", cacheRegion, keys.size());
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to initiate cache warmup", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to initiate cache warmup");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Clear cache by pattern
     */
    @PostMapping("/cache/clear")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> clearCache(@RequestBody Map<String, String> request) {
        try {
            String pattern = request.get("pattern");
            
            if (pattern == null || pattern.trim().isEmpty()) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Pattern is required");
                return ResponseEntity.badRequest().body(response);
            }
            
            performanceService.clearCacheByPattern(pattern);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Cache cleared for pattern: " + pattern);
            response.put("pattern", pattern);
            
            log.info("Cache cleared for pattern: {}", pattern);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to clear cache", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to clear cache");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Track operation performance manually
     */
    @PostMapping("/track")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> trackOperation(@RequestBody Map<String, Object> request) {
        try {
            String operation = (String) request.get("operation");
            Object executionTimeObj = request.get("executionTime");
            
            if (operation == null || executionTimeObj == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Operation name and execution time are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            long executionTime;
            if (executionTimeObj instanceof Number) {
                executionTime = ((Number) executionTimeObj).longValue();
            } else {
                try {
                    executionTime = Long.parseLong(executionTimeObj.toString());
                } catch (NumberFormatException e) {
                    Map<String, Object> response = new HashMap<>();
                    response.put("success", false);
                    response.put("message", "Invalid execution time format");
                    return ResponseEntity.badRequest().body(response);
                }
            }
            
            performanceService.trackOperation(operation, executionTime);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Operation performance tracked successfully");
            response.put("operation", operation);
            response.put("executionTime", executionTime);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to track operation performance", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to track operation performance");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Trigger manual optimization
     */
    @PostMapping("/optimize")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> optimizePerformance() {
        try {
            // Trigger cache optimization
            performanceService.optimizeCache();
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Performance optimization completed");
            response.put("timestamp", System.currentTimeMillis());
            
            log.info("Manual performance optimization triggered");
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to optimize performance", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to optimize performance");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Preload critical data
     */
    @PostMapping("/preload")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> preloadCriticalData() {
        try {
            performanceService.preloadCriticalData();
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Critical data preload initiated");
            response.put("timestamp", System.currentTimeMillis());
            
            log.info("Manual critical data preload triggered");
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to preload critical data", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to preload critical data");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get system health metrics
     */
    @GetMapping("/health")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getSystemHealth() {
        try {
            PerformanceSummary summary = performanceService.getPerformanceSummary();
            
            Map<String, Object> health = new HashMap<>();
            health.put("success", true);
            health.put("timestamp", summary.getGeneratedAt());
            health.put("systemMetrics", summary.getSystemMetrics());
            
            // Add health indicators
            boolean isHealthy = true;
            List<String> warnings = new java.util.ArrayList<>();
            
            if (summary.getSystemMetrics() != null) {
                double memoryUsagePercent = (double) summary.getSystemMetrics().getUsedMemory() / 
                                          summary.getSystemMetrics().getMaxMemory() * 100;
                
                if (memoryUsagePercent > 80) {
                    warnings.add("High memory usage: " + String.format("%.1f%%", memoryUsagePercent));
                    isHealthy = false;
                }
                
                if (summary.getSystemMetrics().getActiveThreads() > 100) {
                    warnings.add("High thread count: " + summary.getSystemMetrics().getActiveThreads());
                }
            }
            
            health.put("healthy", isHealthy);
            health.put("warnings", warnings);
            
            return ResponseEntity.ok(health);
            
        } catch (Exception e) {
            log.error("Failed to get system health", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("healthy", false);
            response.put("message", "Failed to retrieve system health");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }
}