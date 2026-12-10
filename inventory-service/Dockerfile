FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY gateway-service/pom.xml gateway-service/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY product-service/pom.xml product-service/pom.xml
COPY inventory-service/pom.xml inventory-service/pom.xml
COPY sales-service/pom.xml sales-service/pom.xml
COPY report-service/pom.xml report-service/pom.xml
COPY inventory-service/src inventory-service/src
COPY alert-service/src/main/java/com/myf/alert/controller inventory-service/src/main/java/com/myf/alert/controller
COPY alert-service/src/main/java/com/myf/alert/entity inventory-service/src/main/java/com/myf/alert/entity
COPY alert-service/src/main/java/com/myf/alert/event inventory-service/src/main/java/com/myf/alert/event
COPY alert-service/src/main/java/com/myf/alert/repository inventory-service/src/main/java/com/myf/alert/repository
COPY alert-service/src/main/java/com/myf/alert/service inventory-service/src/main/java/com/myf/alert/service
RUN mvn -q -pl inventory-service -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/inventory-service/target/*.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java","-jar","/app/app.jar"]
