# ===================== Stage 1: Build React Frontend =====================
FROM node:20-alpine AS frontend-build
WORKDIR /frontend

# Adjust this path to wherever your React app lives relative to the repo root
COPY frontend/package*.json ./
RUN npm install

COPY frontend/ ./
RUN npm run build
# Vite outputs to /frontend/dist

# ===================== Stage 2: Build Spring Boot Backend =====================
FROM maven:3.9-eclipse-temurin-21 AS backend-build
WORKDIR /app

COPY backend/pom.xml .
RUN mvn dependency:go-offline -B

COPY backend/src ./src

# Copy the Vite build output into Spring Boot's static resources BEFORE packaging
COPY --from=frontend-build /frontend/dist ./src/main/resources/static

RUN mvn clean package -DskipTests -B

# ===================== Stage 3: Run =====================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

COPY --from=backend-build /app/target/*.jar app.jar

ENV PORT=8080
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar", "--server.port=${PORT}"]