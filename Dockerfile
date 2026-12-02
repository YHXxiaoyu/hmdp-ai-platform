# Java 业务服务：多阶段构建
#
# 阶段一用 Maven 镜像编译出 jar，阶段二只留 JRE 运行，
# 最终镜像里没有源码、没有 Maven、没有 JDK，体积和攻击面都小很多。

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# 先拷 pom 单独拉依赖，源码改动时可以复用这层缓存
COPY pom.xml .
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app

# 不用 root 跑业务进程
RUN groupadd -r app && useradd -r -g app app
COPY --from=build /build/target/*.jar app.jar
USER app

EXPOSE 8083
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
