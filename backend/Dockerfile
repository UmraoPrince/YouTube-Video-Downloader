# ==========================================
# Stage 1: Build the Spring Boot application
# ==========================================
FROM maven:3.9.9-eclipse-temurin-21-jammy AS builder

WORKDIR /build

# Cache Maven dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build production jar
COPY src ./src
RUN mvn clean package -DskipTests -B

# ==========================================
# Stage 2: Production runtime image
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

# Copy built JAR from builder stage
COPY --from=builder /build/target/quickfetch-backend-*.jar /app/app.jar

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