package com.dating.match.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 线程池配置。
 * - visitExecutor：RecordVisit 异步落库（PRD §6.5：线程池满拒绝时仅 WARN，不阻塞调用方）
 * - dhMatchScheduler：DH 延迟匹配 15s-2min 进程内调度（PRD §5.2，重启丢任务是接受的 trade-off）
 */
@Slf4j
@Configuration
public class AsyncConfig {

    @Bean("visitExecutor")
    public ThreadPoolTaskExecutor visitExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("visit-record-");
        // 满了直接丢 + WARN，不阻塞 RecordVisit 调用方（visit 列表少几条不影响产品）
        executor.setRejectedExecutionHandler((r, e) ->
                log.warn("visitExecutor queue full, visit record dropped"));
        return executor;
    }

    @Bean("dhMatchScheduler")
    public TaskScheduler dhMatchScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("dh-delayed-match-");
        scheduler.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        return scheduler;
    }
}
