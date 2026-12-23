FROM node:20 AS web
WORKDIR /w
COPY frontend/package*.json ./
RUN npm ci
COPY frontend .
RUN npx vite build --outDir /out --emptyOutDir
FROM maven:3.9-eclipse-temurin-21 AS b
WORKDIR /s
COPY pom.xml .
COPY src src
COPY --from=web /out src/main/resources/static
RUN mvn -q -DskipTests package
FROM eclipse-temurin:21-jre
COPY --from=b /s/target/krikbuzz-live-1.0.0.jar /app.jar
CMD ["java","-jar","/app.jar"]
