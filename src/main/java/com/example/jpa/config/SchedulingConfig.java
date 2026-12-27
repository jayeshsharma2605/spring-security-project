package com.example.jpa.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled jobs (e.g. RefreshTokenService.deleteExpiredTokens). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
