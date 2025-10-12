package com.itech.itech_backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import lombok.extern.slf4j.Slf4j;

import java.util.Properties;

@Configuration
@Profile("production")
@Slf4j
public class ProductionMailConfig {

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String host;

    @Value("${spring.mail.port:587}")
    private int port;

    @Value("${spring.mail.username}")
    private String username;

    @Value("${spring.mail.password}")
    private String password;

    @Bean(name = "javaMailSender")
    @Primary
    public JavaMailSender javaMailSender() {
        // Read directly from environment variables first, fallback to properties
        String envUsername = System.getenv("SMTP_USERNAME");
        String envPassword = System.getenv("SMTP_PASSWORD");
        
        String finalUsername = (envUsername != null && !envUsername.trim().isEmpty()) ? envUsername : username;
        String finalPassword = (envPassword != null && !envPassword.trim().isEmpty()) ? envPassword : password;
        
        log.info("🚀 PRODUCTION MAIL CONFIG LOADING...");
        log.info("📧 MAIL CONFIG DEBUG:");
        log.info("🔧 Host: {}", host);
        log.info("🔧 Port: {}", port);
        log.info("🔧 Username from @Value: {}", username);
        log.info("🔧 Username from ENV: {}", envUsername);
        log.info("🔧 Final Username: {}", finalUsername);
        log.info("🔧 Password from @Value provided: {}", password != null && !password.isEmpty());
        log.info("🔧 Password from ENV provided: {}", envPassword != null && !envPassword.isEmpty());
        log.info("🔧 Profile: production");
        log.info("🔧 This bean should take precedence!");

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(host);
        mailSender.setPort(port);
        mailSender.setUsername(finalUsername);
        mailSender.setPassword(finalPassword);
        
        log.info("✅ PRODUCTION MAIL CONFIG - JavaMailSender configured with final username: '{}'", finalUsername);

        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2");
        props.put("mail.debug", "true");
        
        // Add additional timeout and connection settings for production
        props.put("mail.smtp.connectiontimeout", "30000");
        props.put("mail.smtp.timeout", "30000");
        props.put("mail.smtp.writetimeout", "30000");
        
        // Production-specific settings for Render
        props.put("mail.smtp.ssl.trust", "smtp.gmail.com");
        props.put("mail.smtp.ssl.checkserveridentity", "true");

        // Debug statement removed for enterprise production
        return mailSender;
    }
}

