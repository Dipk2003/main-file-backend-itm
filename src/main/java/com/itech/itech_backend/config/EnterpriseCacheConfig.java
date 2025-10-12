package com.itech.itech_backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Enterprise Redis Cache Configuration
 * - Multi-environment Redis setup
 * - Performance-optimized cache strategies
 * - Security-aware cache policies
 * - TTL-based cache management
 * - Cluster-ready configuration
 */
@Configuration
@EnableCaching
@RequiredArgsConstructor
@Slf4j
public class EnterpriseCacheConfig {

    @Value("${spring.redis.host:localhost}")
    private String redisHost;

    @Value("${spring.redis.port:6379}")
    private int redisPort;

    @Value("${spring.redis.password:}")
    private String redisPassword;

    @Value("${spring.redis.database:0}")
    private int redisDatabase;

    @Value("${cache.ttl.default:3600}")
    private long defaultTtl;

    @Value("${cache.ttl.security:1800}")
    private long securityTtl;

    @Value("${cache.ttl.user:7200}")
    private long userTtl;

    @Value("${cache.ttl.session:1800}")
    private long sessionTtl;

    @Value("${cache.enabled:true}")
    private boolean cacheEnabled;

    private final ObjectMapper objectMapper;

    /**
     * Redis Connection Factory with connection pooling
     */
    @Bean
    @Primary
    public LettuceConnectionFactory redisConnectionFactory() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration();
        config.setHostName(redisHost);
        config.setPort(redisPort);
        config.setDatabase(redisDatabase);
        
        if (!redisPassword.isEmpty()) {
            config.setPassword(redisPassword);
        }

        LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
        
        log.info("Redis connection configured: {}:{}/{}", redisHost, redisPort, redisDatabase);
        return factory;
    }

    /**
     * Redis Template for manual cache operations
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        
        // Use String serializer for keys
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        
        // Use JSON serializer for values
        GenericJackson2JsonRedisSerializer jsonSerializer = 
            new GenericJackson2JsonRedisSerializer(objectMapper);
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);
        
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Enterprise Cache Manager with custom TTL policies
     */
    @Bean
    @Primary
    public CacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        if (!cacheEnabled) {
            log.warn("Cache is DISABLED - using NoOp cache manager");
            return new org.springframework.cache.support.NoOpCacheManager();
        }

        // Default cache configuration
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofSeconds(defaultTtl))
            .serializeKeysWith(org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair
                .fromSerializer(new StringRedisSerializer()))
            .serializeValuesWith(org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair
                .fromSerializer(new GenericJackson2JsonRedisSerializer(objectMapper)))
            .disableCachingNullValues();

        // Cache-specific configurations with optimized TTLs
        Map<String, RedisCacheConfiguration> cacheConfigurations = new HashMap<>();
        
        // Security-related caches (shorter TTL for security)
        cacheConfigurations.put("user-permissions", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        cacheConfigurations.put("user-roles", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        cacheConfigurations.put("user-all-permissions", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        cacheConfigurations.put("role-permissions", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        cacheConfigurations.put("resource-permissions", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        cacheConfigurations.put("subdomain-access", defaultConfig.entryTtl(Duration.ofSeconds(securityTtl)));
        
        // User data caches (longer TTL)
        cacheConfigurations.put("user-profiles", defaultConfig.entryTtl(Duration.ofSeconds(userTtl)));
        cacheConfigurations.put("user-preferences", defaultConfig.entryTtl(Duration.ofSeconds(userTtl)));
        cacheConfigurations.put("user-dashboard", defaultConfig.entryTtl(Duration.ofSeconds(1800)));
        
        // Session caches (medium TTL)
        cacheConfigurations.put("user-sessions", defaultConfig.entryTtl(Duration.ofSeconds(sessionTtl)));
        cacheConfigurations.put("mfa-sessions", defaultConfig.entryTtl(Duration.ofSeconds(600))); // 10 minutes
        
        // Application data caches
        cacheConfigurations.put("subdomain-config", defaultConfig.entryTtl(Duration.ofSeconds(7200))); // 2 hours
        cacheConfigurations.put("system-config", defaultConfig.entryTtl(Duration.ofSeconds(3600))); // 1 hour
        cacheConfigurations.put("email-templates", defaultConfig.entryTtl(Duration.ofSeconds(7200))); // 2 hours
        
        // Business data caches
        cacheConfigurations.put("vendor-data", defaultConfig.entryTtl(Duration.ofSeconds(1800))); // 30 minutes
        cacheConfigurations.put("product-catalog", defaultConfig.entryTtl(Duration.ofSeconds(3600))); // 1 hour
        cacheConfigurations.put("reports-cache", defaultConfig.entryTtl(Duration.ofSeconds(900))); // 15 minutes
        
        // Rate limiting caches (short TTL)
        cacheConfigurations.put("rate-limits", defaultConfig.entryTtl(Duration.ofSeconds(300))); // 5 minutes
        cacheConfigurations.put("login-attempts", defaultConfig.entryTtl(Duration.ofSeconds(1800))); // 30 minutes

        RedisCacheManager cacheManager = RedisCacheManager.builder(connectionFactory)
            .cacheDefaults(defaultConfig)
            .withInitialCacheConfigurations(cacheConfigurations)
            .build();

        log.info("Enterprise Redis Cache Manager configured with {} cache regions", 
                cacheConfigurations.size());
        return cacheManager;
    }

    /**
     * Development-only in-memory cache manager
     */
    @Bean
    @Profile("local")
    public CacheManager devCacheManager() {
        log.info("Using development in-memory cache manager");
        return new org.springframework.cache.concurrent.ConcurrentMapCacheManager(
            "user-permissions", "user-roles", "user-all-permissions", "role-permissions",
            "resource-permissions", "subdomain-access", "user-profiles", "user-preferences",
            "user-sessions", "mfa-sessions", "subdomain-config", "system-config"
        );
    }
}