# Backup of the database

Every night at 2:30 (Madrid), `viv-backup` sends the whole database to a [restic](https://restic.net/) repository
outside the server, encrypted. The last 30 days are kept. On Sundays everything in the repository is read again, to see
that it is not damaged.

The deploy workflow does not touch any of this: if these files change, install them again.

## What is not in the backup

| | If it is lost |
|---|---|
| `RESTIC_PASSWORD` and the access to the repository | **The backups are worth nothing.** Keep them outside the server, for example in a password manager |
| `firebase/service-account.json` | Generate another one in the Firebase console |
| The rest of the `.env` | `JWT_SECRET` and `TURN_SECRET` are made again by the deployment, and everybody has to log in again. The passwords of the database can be new ones |

## Settings

They are in the `.env` of the backend, `/opt/andrtc_backend/.env`, which is not in Git. Only the backup reads them: the
containers do not get them.

| Variable | What it is |
|---|---|
| `RESTIC_REPOSITORY` | Where the backups go: `s3:SERVER/BUCKET/viv` |
| `RESTIC_PASSWORD` | What they are encrypted with. A new one: `openssl rand -hex 32` |
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | The access to the bucket |
| `BACKUP_PING_URL` | Optional: [who to tell](#get-a-warning-when-it-fails) how it went |

The bucket has to be private, and better in a company that is not the one of the server.

### Use the bucket of another project

If another project of the server already has these variables, they can be copied from its `.env`. From then on each
project has its own. Viv goes to a folder of its own in the same bucket, `/viv`, and neither touches the other. Only
these variables are copied: the rest of each `.env` is different. On the server, with the folder of that project in
place of `OTHER`:

<!-- BEGIN copy: backup/test/scenario runs these commands -->
```sh
cd /opt/andrtc_backend
chmod 600 .env
echo >> .env
grep -E '^(RESTIC_PASSWORD|AWS_[A-Z_]+)=' /opt/OTHER/.env >> .env
sed -n 's|^RESTIC_REPOSITORY=.*|&/viv|p' /opt/OTHER/.env >> .env
```
<!-- END copy -->

Do it only once: see first that they are not there with `grep -c '^RESTIC_' .env`. If the password and the access are
the same, who can open one can open both, and a change in one project has to be made in the other too.

## Install it

With the settings in place, from this folder:

```sh
tar -cf - install viv-backup viv-backup.service viv-backup.timer |
  ssh USER@SERVER 'mkdir -p ~/viv-backup && tar -xf - -C ~/viv-backup'
```

And on the server:

```sh
sudo ~/viv-backup/install
```

It makes the first backup, restores it into a temporary database to check it, and has to end with `INSTALLED`. It can be
run again: it does not change the settings nor the backups that are already there.

### Get a warning when it fails

Without this, a failure is only in the log (`journalctl -u viv-backup`). Make a check in
[healthchecks.io](https://healthchecks.io) or similar, once a day, and put its address in `BACKUP_PING_URL`. It only gets to
know whether the backup went well, and it also warns when the server is down and nothing arrives.

## Check it

`sudo viv-backup check` restores the last backup into a temporary database, shows how many rows each table has there and
in the real one, and fails if it is more than 26 hours old. It never touches the real one. Do it once a month.

## Restore it

```sh
sudo viv-backup list
sudo viv-backup restore ID
```

**Whatever has been written since that backup is replaced.** It is first tried in a temporary database, and what there
is now is saved with the tag `before-restore`, which is never removed by itself. `viv-backend` is stopped meanwhile.

On a new server, deploy first, so that there is a database. Then put the same [settings](#settings) in its `.env` and
install this. The first backup it makes is the one of the new database: restore one from before.

## Try the scripts

`backup/test/run` backs up and restores an invented database in containers. It needs Docker.
