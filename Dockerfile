# ==========================================
# Stage 1: Build the React Frontend
# ==========================================
FROM node:20-alpine AS frontend-builder

WORKDIR /app/frontend

COPY frontend/package*.json ./
RUN npm ci || npm install

COPY frontend/ ./
ENV VITE_API_BASE=""
RUN npm run build

# ==========================================
# Stage 2: Build the Spring Boot Backend
# ==========================================
FROM maven:3.9.9-eclipse-temurin-21-jammy AS backend-builder

WORKDIR /build

# Cache Maven dependencies
COPY backend/pom.xml .
RUN mvn dependency:go-offline -B

# Copy backend source
COPY backend/src ./src

# Copy compiled frontend dist into Spring Boot static resources
COPY --from=frontend-builder /app/frontend/dist ./src/main/resources/static

# Build production jar
RUN mvn clean package -DskipTests -B

# ==========================================
# Stage 3: Production runtime image
# ==========================================
FROM eclipse-temurin:21-jre-jammy

# Install curl, ca-certificates, python3 (for yt-dlp), ffmpeg (includes ffprobe), and nodejs (for YouTube JS challenge solving)
RUN apt-get update && \
    apt-get install -y --no-install-recommends \
        curl \
        ca-certificates \
        python3 \
        ffmpeg \
        gnupg && \
    curl -fsSL https://deb.nodesource.com/setup_20.x | bash - && \
    apt-get install -y --no-install-recommends nodejs && \
    node --version && \
    curl -L https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp -o /usr/local/bin/yt-dlp && \
    chmod a+rx /usr/local/bin/yt-dlp && \
    yt-dlp --version && \
    ffmpeg -version && \
    ffprobe -version && \
    apt-get clean && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Ensure directories for media temporary storage exist
RUN mkdir -p /tmp/quickfetch /app/storage && chmod 777 /tmp/quickfetch /app/storage

# Copy built JAR containing both Backend & Frontend from builder stage
COPY --from=backend-builder /build/target/quickfetch-backend-*.jar /app/app.jar

# Render injects $PORT (defaults to 8080 if running locally or standalone)
ENV PORT=8080 \
    QUICKFETCH_YTDLP=yt-dlp \
    QUICKFETCH_FFMPEG=ffmpeg \
    QUICKFETCH_FFPROBE=ffprobe \
    QUICKFETCH_STORAGE_DIR=/tmp/quickfetch \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

# Execute Java with graceful shutdown handling (exec replaces shell process)
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
