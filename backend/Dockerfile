# ---------- 1. 빌드: 소스를 실행 가능한 jar 로 만든다 ----------
FROM maven:3.10-eclipse-temurin-25 AS build
WORKDIR /app

# pom.xml 만 먼저 복사해, 소스만 바뀐 빌드에서는 받아 둔 의존성을 재사용한다
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
# 테스트에는 MySQL 이 필요하므로 이미지 빌드에서는 건너뛴다
RUN mvn -B package -DskipTests

# ---------- 2. 실행: JRE 와 jar 만 담는다 ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# root 가 아닌 전용 계정으로 실행한다
RUN useradd --system --no-create-home spring \
    && mkdir -p /app/logs /app/data/images \
    && chown spring:spring /app/logs /app/data/images
COPY --from=build /app/target/*.jar app.jar
USER spring

# 모집 마감 등 시간 계산을 한국 시간으로 맞춘다
ENV TZ=Asia/Seoul
# db.properties 는 이미지에 넣지 않는다. 없어도 시작하고, 값은 환경 변수(DB_URL 등)로 받는다
ENV SPRING_CONFIG_ONNOTFOUND=ignore
ENV DB_DRIVER=com.mysql.cj.jdbc.Driver

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "app.jar"]
