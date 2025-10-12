package com.itech.itech_backend.config;

import com.itech.itech_backend.filter.JwtFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.http.HttpMethod;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
@Slf4j
public class SecurityConfig {

    private final JwtFilter jwtFilter;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        log.info("Configuring Security with Complete CORS Integration");

        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // === PUBLIC ENDPOINTS (NO AUTH REQUIRED) ===
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(
                    "/actuator/**",
                    "/health/**",
                    "/health",
                    "/api/health",
                    "/api/status",
                    "/api/",
                    "/api",
                    "/socket.io/**",
                    "/ws/**"
                ).permitAll()

                // === ALL AUTH ENDPOINTS (REGISTRATION & LOGIN) ===
                .requestMatchers(
                    "/auth/**",
                    "/api/auth/**",
                    "/api/v1/auth/**"
                ).permitAll()

                // === PUBLIC PRODUCT ENDPOINTS ===
                .requestMatchers(HttpMethod.GET,
                    "/api/products/**",
                    "/api/v1/products/**",
                    "/products/**"
                ).permitAll()

                // === PUBLIC CATEGORY ENDPOINTS ===
                .requestMatchers(HttpMethod.GET,
                    "/api/categories/**",
                    "/api/v1/categories/**",
                    "/categories/**"
                ).permitAll()
                
                // === PUBLIC GENERAL PAGES ===
                .requestMatchers(
                    "/",
                    "/home/**",
                    "/about/**",
                    "/contact/**",
                    "/api/public/**",
                    "/public/**",
                    "/register",
                    "/login",
                    "/verify-otp"
                ).permitAll()

                // === VENDOR ENDPOINTS (REQUIRE VENDOR ROLE) ===
                .requestMatchers(HttpMethod.POST, "/api/products/**").hasRole("VENDOR")
                .requestMatchers(HttpMethod.PUT, "/api/products/**").hasRole("VENDOR")
                .requestMatchers(HttpMethod.DELETE, "/api/products/**").hasRole("VENDOR")
                .requestMatchers("/api/products/vendor/**").hasRole("VENDOR")
                .requestMatchers("/api/v1/products/vendor/**").hasRole("VENDOR")

                // === ADMIN ENDPOINTS ===
                .requestMatchers("/admin/**", "/api/admin/**", "/api/v1/admin/**").hasRole("ADMIN")

                // === BUYER ENDPOINTS (REQUIRE BUYER ROLE) ===
                .requestMatchers(
                    "/api/buyer/**",
                    "/api/v1/buyer/**",
                    "/buyer/**",
                    "/api/cart/**",
                    "/api/orders/**",
                    "/api/wishlist/**",
                    "/api/reviews/**",
                    "/api/inquiries/**"
                ).hasAnyRole("BUYER", "USER", "ADMIN")
                
                // === NOTIFICATION ENDPOINTS (PUBLIC ACCESS) ===
                .requestMatchers(
                    "/api/notifications/**"
                ).permitAll()
                
                // === GENERAL USER ENDPOINTS (BUYER, SELLER, etc.) ===
                .requestMatchers(
                    "/api/user/**",
                    "/api/profile/**",
                    "/dashboard",
                    "/api/dashboard/**"
                ).hasAnyRole("BUYER", "SELLER", "ADMIN", "USER", "VENDOR")

                // === ALL OTHER ENDPOINTS ===
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        log.info("Security configuration completed with CORS integration");
        return http.build();
    }


    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}