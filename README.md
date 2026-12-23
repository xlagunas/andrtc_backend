# AndRTC Backend [![Build & Deploy](https://github.com/xlagunas/andrtc_backend/actions/workflows/deploy.yml/badge.svg?branch=master)](https://github.com/xlagunas/andrtc_backend/actions/workflows/deploy.yml)

This is the backend server for the AndRTC app
## Getting Started

This is a gradle based project so in order to compile it, just run 
```
./gradlew build
```

Once the process finishes, there will be an executable jar inside ```/build/libs/```
 
### Installing

Couldn't be easier to start, just run ```java -jar andrtc-{version}.jar```. That will start a tomcat server listening at port 8080 of your machine

### Configuration

The server does not start without `JWT_SECRET`, the key that signs the session tokens: base64 of at
least 64 random bytes. For local development, add one to `.env` (git-ignored, read by docker compose):

```
printf '\nJWT_SECRET=%s\n' "$(openssl rand -base64 64 | tr -d '\n')" >> .env
```

To run the jar or the IDE configuration directly, set it as an environment variable. In production the
deploy workflow generates it on the server the first time. To rotate it, delete the `JWT_SECRET` line
from `/opt/andrtc_backend/.env` and deploy again; every user has to log in again.

`GOOGLE_CLIENT_IDS` turns on Google login: the comma-separated client IDs whose tokens are accepted.
They are not secrets. Without it, Google login answers `UNSUPPORTED_PROVIDER` and password login works
as always.

### Push notifications

Devices are notified of calls and friend requests through the Firebase Cloud Messaging HTTP v1 API,
which needs a service account key of the Firebase project the Android app is built with. Without it
the server runs normally, with push off (a warning says so at startup).

1. In the [Firebase console](https://console.firebase.google.com), open the project, then
   *Project settings > Cloud Messaging*, and check that *Firebase Cloud Messaging API (V1)* is enabled.
2. In *Project settings > Service accounts*, choose *Generate new private key*.
3. Save the file as `firebase/service-account.json`, next to `docker-compose.yml`
   (`/opt/andrtc_backend` in production). The container runs as an unprivileged user, so the file must
   be readable by others (`chmod 644`); restrict the parent directory if the host has other users.
4. Restart: `docker compose up -d --force-recreate viv-backend`.

To run the jar or the IDE configuration directly, set `FIREBASE_CREDENTIALS_FILE` to the path of the
file. It is a secret and this repository is public: never commit it.

## Running the tests

In order to run the tests, just ```./gradlew test```

## Deployment

This section is currently under construction
