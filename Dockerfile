# ---------- 阶段 1：构建前端 ----------
FROM node:20-alpine AS web
WORKDIR /web
COPY web/package*.json ./
RUN npm ci --no-fund --no-audit
COPY web/ ./
RUN npm run build

# ---------- 阶段 2：构建后端 ----------
FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /server
COPY server/pom.xml ./
RUN mvn -q -e dependency:go-offline
COPY server/ ./
RUN mvn -q package -DskipTests

# ---------- 阶段 3：运行（单容器托管后端 + 前端静态资源） ----------
FROM eclipse-temurin:21-jre
# curl：healthcheck；sqlite3：e2e/演示脚本在容器内回溯时间链造超期数据
# （macOS bind-mount 下宿主机直写会与容器 JDBC 并发冲突损坏库，见 docs/test-data-rules.md）
RUN apt-get update && apt-get install -y --no-install-recommends curl sqlite3 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=server /server/target/*.jar app.jar
COPY --from=web /web/dist /app/static
ENV TZ=Asia/Shanghai \
    SPRING_DATASOURCE_URL=jdbc:sqlite:/data/issueloop.db \
    APP_UPLOAD_DIR=/data/uploads \
    JAVA_OPTS=""
EXPOSE 8080
VOLUME /data
HEALTHCHECK --interval=15s --timeout=5s --retries=10 --start-period=40s \
  CMD curl -sf http://localhost:8080/api/ping >/dev/null || exit 1
ENTRYPOINT ["sh", "-c", "java -Duser.timezone=Asia/Shanghai $JAVA_OPTS -jar app.jar"]
