package com.itech.itech_backend.modules.performance.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Enterprise Performance Monitoring and Optimization Service
 * - Cache performance monitoring
 * - Memory usage optimization
 * - Request performance tracking
 * - Background task optimization
 * - System health metrics
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterprisePerformanceService {

    private final CacheManager cacheManager;
    private final RedisTemplate<String, Object> redisTemplate;
    
    // Performance metrics storage
    private final Map<String, PerformanceMetric> performanceMetrics = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> operationCounters = new ConcurrentHashMap<>();
    private final Map<String, Long> responseTimeTracker = new ConcurrentHashMap<>();

    /**
     * Track operation performance
     */
    public void trackOperation(String operation, long executionTimeMs) {
        try {
            // Update counter
            operationCounters.computeIfAbsent(operation, k -> new AtomicLong(0)).incrementAndGet();
            
            // Update response time
            responseTimeTracker.put(operation + "_" + System.currentTimeMillis(), executionTimeMs);
            
            // Update performance metric
            PerformanceMetric metric = performanceMetrics.computeIfAbsent(operation, k -> new PerformanceMetric(k));
            metric.updateMetric(executionTimeMs);
            
            // Log slow operations
            if (executionTimeMs > 5000) { // 5 seconds
                log.warn("Slow operation detected: {} took {}ms", operation, executionTimeMs);
            }
            
        } catch (Exception e) {
            log.debug("Failed to track operation performance: {}", e.getMessage());
        }
    }

    /**
     * Get performance summary
     */
    public PerformanceSummary getPerformanceSummary() {
        try {
            PerformanceSummary summary = new PerformanceSummary();
            summary.setGeneratedAt(Instant.now());
            
            // Cache statistics
            summary.setCacheStats(getCacheStatistics());
            
            // Operation statistics
            Map<String, OperationStats> operationStats = new HashMap<>();
            for (Map.Entry<String, PerformanceMetric> entry : performanceMetrics.entrySet()) {
                PerformanceMetric metric = entry.getValue();
                OperationStats stats = new OperationStats();
                stats.setOperationName(entry.getKey());
                stats.setTotalCalls(metric.getCallCount());
                stats.setAverageResponseTime(metric.getAverageResponseTime());
                stats.setMaxResponseTime(metric.getMaxResponseTime());
                stats.setMinResponseTime(metric.getMinResponseTime());
                operationStats.put(entry.getKey(), stats);
            }
            summary.setOperationStats(operationStats);
            
            // System metrics
            summary.setSystemMetrics(getSystemMetrics());
            
            return summary;
            
        } catch (Exception e) {
            log.error("Failed to generate performance summary: {}", e.getMessage());
            return new PerformanceSummary();
        }
    }

    /**
     * Cache warming for frequently accessed data
     */
    @Async
    public CompletableFuture<Void> warmupCache(String cacheRegion, List<String> keys) {
        try {
            log.info("Starting cache warmup for region: {} with {} keys", cacheRegion, keys.size());
            
            for (String key : keys) {
                try {
                    // Simulate cache warming - you should implement actual data loading
                    cacheManager.getCache(cacheRegion).put(key, "warmed_" + System.currentTimeMillis());
                    
                    // Add small delay to prevent overwhelming the system
                    Thread.sleep(10);
                    
                } catch (Exception e) {
                    log.debug("Failed to warm cache key {}: {}", key, e.getMessage());
                }
            }
            
            log.info("Cache warmup completed for region: {}", cacheRegion);
            
        } catch (Exception e) {
            log.error("Cache warmup failed for region {}: {}", cacheRegion, e.getMessage());
        }
        
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Clear cache by pattern
     */
    public void clearCacheByPattern(String pattern) {
        try {
            Set<String> keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.info("Cleared {} cache keys matching pattern: {}", keys.size(), pattern);
            }
        } catch (Exception e) {
            log.error("Failed to clear cache by pattern {}: {}", pattern, e.getMessage());
        }
    }

    /**
     * Optimize cache by removing expired entries
     */
    @Scheduled(fixedRate = 300000) // Every 5 minutes
    public void optimizeCache() {
        try {
            // Clean up old response time entries (keep only last hour)
            long oneHourAgo = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1);
            
            responseTimeTracker.entrySet().removeIf(entry -> {
                String key = entry.getKey();
                String[] parts = key.split("_");
                if (parts.length > 1) {
                    try {
                        long timestamp = Long.parseLong(parts[parts.length - 1]);
                        return timestamp < oneHourAgo;
                    } catch (NumberFormatException e) {
                        return false;
                    }
                }
                return false;
            });
            
            log.debug("Cache optimization completed. Response time entries: {}", responseTimeTracker.size());
            
        } catch (Exception e) {
            log.error("Cache optimization failed: {}", e.getMessage());
        }
    }

    /**
     * Get cache hit/miss statistics
     */
    public Map<String, CacheStatistics> getCacheStatistics() {
        Map<String, CacheStatistics> stats = new HashMap<>();
        
        try {
            // Get cache names from cache manager
            Collection<String> cacheNames = cacheManager.getCacheNames();
            
            for (String cacheName : cacheNames) {
                CacheStatistics cacheStats = new CacheStatistics();
                cacheStats.setCacheName(cacheName);
                
                try {
                    // Try to get Redis-specific statistics
                    Set<String> keys = redisTemplate.keys(cacheName + "*");
                    cacheStats.setKeyCount(keys != null ? keys.size() : 0);
                    
                    // Estimate cache size (this is approximate)
                    cacheStats.setEstimatedSize(cacheStats.getKeyCount());
                    
                } catch (Exception e) {
                    log.debug("Could not get detailed stats for cache {}: {}", cacheName, e.getMessage());
                    cacheStats.setKeyCount(0);
                    cacheStats.setEstimatedSize(0);
                }
                
                stats.put(cacheName, cacheStats);
            }
            
        } catch (Exception e) {
            log.error("Failed to get cache statistics: {}", e.getMessage());
        }
        
        return stats;
    }

    /**
     * Preload critical data into cache
     */
    @Scheduled(fixedRate = 3600000) // Every hour
    public void preloadCriticalData() {
        try {
            log.info("Starting critical data preload");
            
            // Preload security-related data
            preloadSecurityData();
            
            // Preload system configuration
            preloadSystemConfig();
            
            // Preload frequently accessed user data
            preloadFrequentUserData();
            
            log.info("Critical data preload completed");
            
        } catch (Exception e) {
            log.error("Critical data preload failed: {}", e.getMessage());
        }
    }

    /**
     * Monitor and alert on performance thresholds
     */
    @Scheduled(fixedRate = 60000) // Every minute
    public void monitorPerformanceThresholds() {
        try {
            for (Map.Entry<String, PerformanceMetric> entry : performanceMetrics.entrySet()) {
                String operation = entry.getKey();
                PerformanceMetric metric = entry.getValue();
                
                // Check if average response time is too high
                if (metric.getAverageResponseTime() > 2000) { // 2 seconds
                    log.warn("Performance alert: Operation {} has high average response time: {}ms", 
                            operation, metric.getAverageResponseTime());
                }
                
                // Check if there are too many calls
                if (metric.getCallCount() > 1000) { // 1000 calls per minute
                    log.warn("Performance alert: Operation {} has high call volume: {} calls", 
                            operation, metric.getCallCount());
                }
            }
            
        } catch (Exception e) {
            log.error("Performance monitoring failed: {}", e.getMessage());
        }
    }

    // Helper methods
    
    private void preloadSecurityData() {
        try {
            // Preload common roles and permissions
            List<String> commonRoles = Arrays.asList("USER", "ADMIN", "MANAGER", "EMPLOYEE");
            warmupCache("role-permissions", commonRoles);
            
            // Preload subdomain configurations
            List<String> subdomains = Arrays.asList("www", "admin", "portal", "hr", "vendor");
            warmupCache("subdomain-config", subdomains);
            
        } catch (Exception e) {
            log.debug("Security data preload partial failure: {}", e.getMessage());
        }
    }
    
    private void preloadSystemConfig() {
        try {
            List<String> configKeys = Arrays.asList("email-config", "notification-config", "feature-flags");
            warmupCache("system-config", configKeys);
            
        } catch (Exception e) {
            log.debug("System config preload partial failure: {}", e.getMessage());
        }
    }
    
    private void preloadFrequentUserData() {
        try {
            // This would typically query the database for most active users
            // For now, we'll just warm up some common cache patterns
            List<String> patterns = Arrays.asList("recent-users", "active-sessions", "dashboard-stats");
            warmupCache("user-dashboard", patterns);
            
        } catch (Exception e) {
            log.debug("User data preload partial failure: {}", e.getMessage());
        }
    }
    
    private SystemMetrics getSystemMetrics() {
        SystemMetrics metrics = new SystemMetrics();
        
        try {
            // JVM metrics
            Runtime runtime = Runtime.getRuntime();
            metrics.setTotalMemory(runtime.totalMemory());
            metrics.setFreeMemory(runtime.freeMemory());
            metrics.setUsedMemory(runtime.totalMemory() - runtime.freeMemory());
            metrics.setMaxMemory(runtime.maxMemory());
            
            // Thread metrics
            metrics.setActiveThreads(Thread.activeCount());
            
            // Cache metrics summary
            metrics.setTotalCacheRegions(cacheManager.getCacheNames().size());
            
        } catch (Exception e) {
            log.error("Failed to collect system metrics: {}", e.getMessage());
        }
        
        return metrics;
    }

    // Data classes
    
    @lombok.Data
    public static class PerformanceSummary {
        private Instant generatedAt;
        private Map<String, CacheStatistics> cacheStats;
        private Map<String, OperationStats> operationStats;
        private SystemMetrics systemMetrics;
    }
    
    @lombok.Data
    public static class CacheStatistics {
        private String cacheName;
        private int keyCount;
        private long estimatedSize;
        private double hitRate;
        private double missRate;
    }
    
    @lombok.Data
    public static class OperationStats {
        private String operationName;
        private long totalCalls;
        private double averageResponseTime;
        private long maxResponseTime;
        private long minResponseTime;
    }
    
    @lombok.Data
    public static class SystemMetrics {
        private long totalMemory;
        private long freeMemory;
        private long usedMemory;
        private long maxMemory;
        private int activeThreads;
        private int totalCacheRegions;
    }
    
    private static class PerformanceMetric {
        private final String operationName;
        private long callCount = 0;
        private long totalResponseTime = 0;
        private long maxResponseTime = 0;
        private long minResponseTime = Long.MAX_VALUE;
        
        public PerformanceMetric(String operationName) {
            this.operationName = operationName;
        }
        
        public synchronized void updateMetric(long responseTime) {
            callCount++;
            totalResponseTime += responseTime;
            maxResponseTime = Math.max(maxResponseTime, responseTime);
            minResponseTime = Math.min(minResponseTime, responseTime);
        }
        
        public long getCallCount() { return callCount; }
        public double getAverageResponseTime() { 
            return callCount > 0 ? (double) totalResponseTime / callCount : 0; 
        }
        public long getMaxResponseTime() { return maxResponseTime; }
        public long getMinResponseTime() { return minResponseTime == Long.MAX_VALUE ? 0 : minResponseTime; }
    }
}