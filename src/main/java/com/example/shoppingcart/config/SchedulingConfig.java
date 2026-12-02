package com.example.shoppingcart.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} methods, used by the outbox publisher.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
