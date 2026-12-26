# Stage 1: Build JAR voi Maven & JDK 21
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

# Copy pom.xml truoc de tan dung cache dependency Docker
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# Stage 2: Runtime image gon nhe voi JRE 21
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Cai dat timezone Viet Nam va tao user non-root bao mat
RUN apk add --no-cache tzdata curl \
    && cp /usr/share/zoneinfo/Asia/Ho_Chi_Minh /etc/localtime \
    && echo "Asia/Ho_Chi_Minh" > /etc/timezone \
    && addgroup -S studymate && adduser -S studymate -G studymate \
    && mkdir -p /app/uploads/chat \
    && chown -R studymate:studymate /app

COPY --from=builder /workspace/target/*.jar /app/app.jar
RUN chown studymate:studymate /app/app.jar

USER studymate

EXPOSE 8080
ENV JAVA_OPTS="-Xms128m -Xmx512m -Duser.timezone=Asia/Ho_Chi_Minh"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dspring.profiles.active=prod -jar /app/app.jar"]
