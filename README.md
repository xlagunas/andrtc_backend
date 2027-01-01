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

### Calls (TURN server)

When two phones cannot reach each other directly, the call goes through `coturn`, which runs from
`docker-compose.yml`. `GET /call/ice-servers` gives each user a credential for it that lasts 24 hours,
signed with `TURN_SECRET`, which both share.

`docker compose` needs `TURN_SECRET` in `.env`; the deploy workflow creates it in production. For local
development:

```
printf '\nTURN_SECRET=%s\n' "$(openssl rand -hex 32)" >> .env
```

`TURN_HOST` is the public name of the server (`turn.viv.xlagunas.dev` by default). It must point straight
at the VPS: TURN is not HTTP, so it does not go through Caddy. The firewall has to let in **3478 UDP and
TCP** and **49160-49359 UDP**.

Running the jar or the IDE configuration without these variables works: the list of servers is empty.

### Backups

In production the database is backed up every night, encrypted, outside the server. It is installed apart from the
deployment, and needs these variables in `/opt/andrtc_backend/.env`: `RESTIC_REPOSITORY`, `RESTIC_PASSWORD`,
`AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY`. How to set it up, check it and restore it: [backup/README.md](backup/README.md).

## Deployment

Every push to `master` runs the tests, builds the image and deploys it to the VPS.

GitHub enters the server with an SSH key that **can only deploy**: whatever it asks for, the server runs
`deploy/viv-ci-deploy`, which only accepts a commit that is in `master` and takes its compose file from
GitHub. The key gets no shell, copies no files and opens no tunnels. viv-node uses the same script, with
a key of its own.

To set it up, from this folder. The deployment never updates the script: if it changes, copy it again.

```
ssh USER@SERVER 'mkdir -p ~/bin && cat > ~/bin/new && chmod 755 ~/bin/new && mv ~/bin/new ~/bin/viv-ci-deploy' < deploy/viv-ci-deploy
ssh-keygen -t ed25519 -N '' -C github-andrtc_backend -f deploy_key
```

Add the public key to `~/.ssh/authorized_keys` of the server, in one line with its limit:

```
restrict,command="/home/xavi/bin/viv-ci-deploy andrtc_backend" ssh-ed25519 PUBLIC-KEY github-andrtc_backend
```

Save the private one as the secret `DEPLOY_KEY` of the repository, next to `VPS_HOST` and `VPS_USER`, and
delete both files. `deploy/known_hosts` has the identity of the server: if the server changes, change it too.

The version that runs is the one of the commit. Running `docker compose up` by hand on the VPS uses the
`latest` image unless you set `APP_TAG`.
