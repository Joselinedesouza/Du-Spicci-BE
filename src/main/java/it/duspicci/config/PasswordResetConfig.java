package it.duspicci.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class PasswordResetConfig {
    /** L'invio non rallenta la risposta e non rivela se l'email è registrata. */
    @Bean("passwordResetExecutor")
    public Executor passwordResetExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("password-reset-");
        return executor;
    }
}
