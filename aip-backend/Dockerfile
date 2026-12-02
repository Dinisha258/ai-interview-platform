# 后端镜像:多阶段构建(容器内完成Maven打包,宿主机无需装Java/Maven)
FROM maven:3.8-eclipse-temurin-8 AS build
WORKDIR /src
COPY pom.xml .
COPY ruoyi-common/pom.xml ruoyi-common/
COPY ruoyi-system/pom.xml ruoyi-system/
COPY ruoyi-framework/pom.xml ruoyi-framework/
COPY ruoyi-quartz/pom.xml ruoyi-quartz/
COPY ruoyi-generator/pom.xml ruoyi-generator/
COPY ruoyi-admin/pom.xml ruoyi-admin/
# 先下载依赖层(源码未变时命中缓存)
RUN mvn -q -B dependency:go-offline -pl ruoyi-admin -am || true
COPY . .
RUN mvn -q -B clean package -pl ruoyi-admin -am -DskipTests

FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=build /src/ruoyi-admin/target/ruoyi-admin.jar app.jar
EXPOSE 9080
ENTRYPOINT ["java", "-jar", "app.jar"]
