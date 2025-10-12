package com.itech.itech_backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import lombok.extern.slf4j.Slf4j;
import javax.annotation.PostConstruct;

import java.util.Properties;

@Configuration
@Slf4j
public class ProductionMailConfig {

    @PostConstruct
    public void init() {
        log.info("🚀 ProductionMailConfig INITIALIZED in profile: {}", System.getProperty("spring.profiles.active"));
        log.info("📧 Environment SMTP_USERNAME: {}", System.getenv("SMTP_USERNAME"));
        log.info("🔐 Environment SMTP_PASSWORD exists: {}", System.getenv("SMTP_PASSWORD") != null);
    }

    @Bean(name = "javaMailSender")
    @Primary
    public JavaMailSender javaMailSender() {
        log.info("🚀 CREATING CUSTOM JavaMailSender BEAN");
        
        // Force reading from environment variables
        String envUsername = System.getenv("SMTP_USERNAME");
        String envPassword = System.getenv("SMTP_PASSWORD");
        
        // Fallback values - these should NOT be used in production
        String fallbackUsername = System.getProperty("spring.mail.username", "your-email@gmail.com");
        String fallbackPassword = System.getProperty("spring.mail.password", "your-password");
        
        String finalUsername = (envUsername != null && !envUsername.trim().isEmpty()) ? envUsername : fallbackUsername;
        String finalPassword = (envPassword != null && !envPassword.trim().isEmpty()) ? envPassword : fallbackPassword;
        
        log.error("📧 CRITICAL: SMTP Configuration Debug");
        log.error("🔧 Environment SMTP_USERNAME: '{}'", envUsername);
        log.error("🔧 Environment SMTP_PASSWORD provided: {}", envPassword != null && !envPassword.isEmpty());
        log.error("🔧 Fallback Username: '{}'", fallbackUsername);
        log.error("🔧 FINAL USERNAME BEING USED: '{}'", finalUsername);
        log.error("🔧 FINAL PASSWORD PROVIDED: {}", finalPassword != null && !finalPassword.isEmpty());
        
        if ("your-email@gmail.com".equals(finalUsername)) {
            log.error("❌ CRITICAL ERROR: Using fallback email address! Environment variables not loaded!");
            log.error("❌ This will cause authentication failure!");
        } else {
            log.info("✅ SUCCESS: Using environment variable for SMTP username");
        }

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("smtp.gmail.com");
        mailSender.setPort(587);
        mailSender.setUsername(finalUsername);
        mailSender.setPassword(finalPassword);
        
        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2");
        props.put("mail.debug", "true");
        
        // Connection settings
        props.put("mail.smtp.connectiontimeout", "30000");
        props.put("mail.smtp.timeout", "30000");
        props.put("mail.smtp.writetimeout", "30000");
        props.put("mail.smtp.ssl.trust", "smtp.gmail.com");
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        
        log.error("✅ CUSTOM JavaMailSender CREATED with username: '{}'", finalUsername);
        return mailSender;
    }
}

