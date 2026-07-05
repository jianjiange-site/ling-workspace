package com.dating.mobilegateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * BFF 聚合专用线程池（design §5.3 / §3）。
 *
 * 关键约束：用 newVirtualThreadPerTaskExecutor()——每个并发子调用一个虚拟线程，
 * 阻塞等下游 gRPC 时自动从载体线程 unmount；不要喂给固定平台线程池（会失去 unmount 能力）。
 * 与 Tomcat 请求线程隔离，避免下游慢调用拖垮入口（design §5.3 注意项）。
 */
@Configuration
public class BffExecutorConfig {

    /** BFF 并发编排执行器；按场景 CompletableFuture.supplyAsync(..., bffExecutor) 使用 */
    @Bean(name = "bffExecutor", destroyMethod = "close")
    public ExecutorService bffExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
