# Stage 1: Build bằng Maven & JDK 21 (tận dụng Docker layer cache cho pom.xml)
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime JRE 21 Alpine gọn nhẹ
FROM eclipse-temurin:21-jre-alpine
ENV TZ=Asia/Ho_Chi_Minh \
    JAVA_TOOL_OPTIONS="-Xms128m -Xmx256m"
WORKDIR /app
RUN addgroup -S foodhub && adduser -S foodhub -G foodhub
COPY --from=builder --chown=foodhub:foodhub /app/target/*.jar app.jar
USER foodhub
EXPOSE 8080
ENTRYPOINT ["java", "-Dsun.net.inetaddr.ttl=3", "-Dsun.net.inetaddr.negative.ttl=0", "-jar", "app.jar"]
