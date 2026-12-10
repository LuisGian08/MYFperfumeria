FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY gateway-service/pom.xml gateway-service/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY product-service/pom.xml product-service/pom.xml
COPY inventory-service/pom.xml inventory-service/pom.xml
COPY sales-service/pom.xml sales-service/pom.xml
COPY report-service/pom.xml report-service/pom.xml
COPY sales-service/src sales-service/src
COPY report-service/src/main/java/com/myf/report/controller sales-service/src/main/java/com/myf/report/controller
COPY report-service/src/main/java/com/myf/report/dto sales-service/src/main/java/com/myf/report/dto
COPY report-service/src/main/java/com/myf/report/entity sales-service/src/main/java/com/myf/report/entity
COPY report-service/src/main/java/com/myf/report/event sales-service/src/main/java/com/myf/report/event
COPY report-service/src/main/java/com/myf/report/repository sales-service/src/main/java/com/myf/report/repository
COPY report-service/src/main/java/com/myf/report/service sales-service/src/main/java/com/myf/report/service
RUN mvn -q -pl sales-service -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/sales-service/target/*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java","-jar","/app/app.jar"]
