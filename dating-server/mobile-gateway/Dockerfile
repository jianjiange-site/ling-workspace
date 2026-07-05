# mobile-gateway 镜像（design §8：复用 example-service 模板）
# builder: maven:3.9-temurin-21 → runtime: temurin:21-jre-alpine
FROM maven:3.9-temurin-21 AS builder
WORKDIR /build
# 先拷 pom 预热依赖缓存（含从共享 Nexus 拉 user-proto，需 ~/.m2/settings.xml 配好凭据）
COPY pom.xml .
RUN mvn -q -B dependency:go-offline || true
COPY src ./src
RUN mvn -q -B clean package -DskipTests

FROM temurin:21-jre-alpine
WORKDIR /app
# 红线 5：JVM 统一 UTC
ENV TZ=UTC
ENV JAVA_OPTS="-Duser.timezone=UTC"
COPY --from=builder /build/target/mobile-gateway-*.jar app.jar
EXPOSE 8080
# 健康检查接 Actuator（design §8）
HEALTHCHECK --interval=15s --timeout=3s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
