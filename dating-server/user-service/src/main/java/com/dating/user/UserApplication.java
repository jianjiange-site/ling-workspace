package com.dating.user;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * user-service 启动类。
 * 纯 gRPC 身份/资料领域服务：对外只暴露 gRPC（9090）+ Actuator（8080）。
 */
@SpringBootApplication
@MapperScan("com.dating.user.mapper")
public class UserApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserApplication.class, args);
    }
}
