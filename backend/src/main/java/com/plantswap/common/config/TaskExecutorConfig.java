package com.plantswap.common.config;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * The STOMP broker registers its own executor beans, which makes Boot skip its default
 * {@code applicationTaskExecutor}. Declare it explicitly (same builder/properties) for async mail.
 */
@Configuration
public class TaskExecutorConfig {

    @Bean(name = "applicationTaskExecutor")
    ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }
}
