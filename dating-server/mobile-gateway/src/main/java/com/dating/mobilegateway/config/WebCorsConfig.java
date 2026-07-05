package com.dating.mobilegateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.Arrays;
import java.util.List;

/**
 * CORS（design §5.4：CORS 在 gateway，IP 限流在 Nginx）。配置走 Nacos 可调。
 */
@Configuration
public class WebCorsConfig {

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter(
            @Value("${gateway.cors.allowed-origins:*}") String allowedOrigins,
            @Value("${gateway.cors.allowed-methods:GET,POST,PUT,DELETE,OPTIONS}") String allowedMethods) {

        CorsConfiguration cfg = new CorsConfiguration();
        List<String> origins = Arrays.asList(allowedOrigins.split(","));
        if (origins.contains("*")) {
            cfg.addAllowedOriginPattern("*");   // 携带 Authorization 头时不能用通配 origin，改 pattern
        } else {
            origins.forEach(cfg::addAllowedOrigin);
        }
        Arrays.asList(allowedMethods.split(",")).forEach(cfg::addAllowedMethod);
        cfg.addAllowedHeader("*");
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);   // 仅次于 TraceIdFilter
        return bean;
    }
}
