package com.dating.mobilegateway;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * mobile-gateway 启动类（design: docs/mobile-gateway-design.md）。
 *
 * 形态：移动端 REST→gRPC BFF 网关。
 *   - 对外只暴露 REST(8080)，承载鉴权(JWT) + 协议转换 + 限流 + BFF 聚合；
 *   - 下游业务一律 gRPC client 寻址（discovery:///user-service），不直连别人库（红线 2/3）；
 *   - 持久层仅鉴权域 auth_* 两表，业务数据全部 gRPC 调下游（design §4）。
 */
@SpringBootApplication
@MapperScan("com.dating.mobilegateway.mapper")
public class MobileGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(MobileGatewayApplication.class, args);
    }
}
