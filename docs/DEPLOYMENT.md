# Share N Care — Deployment Guide

## Prerequisites

| Tool | Minimum Version |
|------|----------------|
| Docker | 24.x |
| Docker Compose | 2.24.x |
| Android Studio | Ladybug (2024.2.x) or newer |
| JDK | 17 |
| Python (for local backend dev) | 3.12 |

---

## 1. Server Preparation

### 1.1 Provision a VPS

Minimum spec: 2 vCPU, 2 GB RAM, 20 GB SSD.  
Recommended OS: Ubuntu 24.04 LTS.

Open these firewall ports:

| Port | Protocol | Purpose |
|------|----------|---------|
| 80 | TCP | HTTP → HTTPS redirect |
| 443 | TCP | HTTPS (API + WebSocket) |
| 3478 | UDP+TCP | STUN/TURN |
| 5349 | UDP+TCP | TURN over TLS |
| 49152–65535 | UDP | TURN relay range |

### 1.2 Obtain TLS Certificates

```bash
# Using Certbot (Let's Encrypt)
apt install certbot
certbot certonly --standalone -d your-domain.com

# Copy certs for Nginx
cp /etc/letsencrypt/live/your-domain.com/fullchain.pem infra/nginx/ssl/
cp /etc/letsencrypt/live/your-domain.com/privkey.pem  infra/nginx/ssl/
```

---

## 2. Backend Deployment

### 2.1 Configure Environment

```bash
cp .env.template .env
# Edit .env — fill ALL values marked REPLACE_WITH_...
nano .env
```

Generate a strong secret key:
```bash
python3 -c "import secrets; print(secrets.token_hex(32))"
```

Generate a TURN static secret:
```bash
python3 -c "import secrets; print(secrets.token_hex(24))"
```

### 2.2 Build and Start

```bash
docker compose up --build -d
```

### 2.3 Verify

```bash
# Health check
curl https://your-domain.com/api/v1/health

# Expected response:
# {"status":"ok","version":"1.0.0","db":"connected"}
```

### 2.4 Database Migrations

Migrations run automatically on startup via SQLAlchemy `create_all`.  
For production use Alembic:

```bash
docker compose exec api alembic upgrade head
```

### 2.5 Logs

```bash
docker compose logs -f api        # API logs
docker compose logs -f db         # PostgreSQL logs
docker compose logs -f coturn     # TURN server logs
docker compose logs -f nginx      # Nginx access/error logs
```

---

## 3. Android Build

### 3.1 Configure

```bash
cd android
cp local.properties.template local.properties
# Edit local.properties:
#   sdk.dir = /path/to/Android/Sdk
#   BACKEND_URL = https://your-domain.com
#   STUN_SERVER = stun:stun.l.google.com:19302
```

### 3.2 Debug APK

```bash
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### 3.3 Release APK

Create a keystore (one time):
```bash
keytool -genkeypair -v \
  -keystore sharencare-release.keystore \
  -alias sharencare \
  -keyalg RSA -keysize 2048 \
  -validity 10000
```

Add signing config to `local.properties`:
```
KEYSTORE_PATH=../sharencare-release.keystore
KEYSTORE_PASSWORD=your_keystore_pass
KEY_ALIAS=sharencare
KEY_PASSWORD=your_key_pass
```

Add signing block to `app/build.gradle.kts` `release` buildType:
```kotlin
signingConfig = signingConfigs.create("release") {
    storeFile = file(project.findProperty("KEYSTORE_PATH") ?: "")
    storePassword = project.findProperty("KEYSTORE_PASSWORD") as String? ?: ""
    keyAlias = project.findProperty("KEY_ALIAS") as String? ?: ""
    keyPassword = project.findProperty("KEY_PASSWORD") as String? ?: ""
}
```

Build release:
```bash
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

### 3.4 Run Unit Tests

```bash
./gradlew test
```

### 3.5 Run Instrumented Tests (requires connected device or emulator)

```bash
./gradlew connectedAndroidTest
```

---

## 4. Coturn Configuration

Edit `infra/coturn/turnserver.conf`:

1. Set `listening-ip` and `external-ip` to your server's public IP.
2. Set `cert` and `pkey` to your TLS certificate paths.
3. Ensure `static-auth-secret` matches `TURN_SECRET` in `.env`.
4. The Docker Compose file uses `network_mode: host` for coturn — this is required for UDP relay to work correctly.

Verify TURN is reachable using [Trickle ICE](https://webrtc.github.io/samples/src/content/peerconnection/trickle-ice/) with your credentials.

---

## 5. Scaling

For multi-instance API deployment:

1. Replace the in-memory `ConnectionManager` with a Redis Pub/Sub backend.
2. Add `redis:` service to `docker-compose.yml`.
3. Use a load balancer with sticky sessions for WebSocket connections.

---

## 6. Maintenance

### Backup Database
```bash
docker compose exec db pg_dump -U snc sharencare > backup_$(date +%Y%m%d).sql
```

### Update Containers
```bash
docker compose pull
docker compose up --build -d
```

### Certificate Renewal
```bash
certbot renew
docker compose restart nginx
```