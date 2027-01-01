#!/usr/bin/env bash
# Tries viv-ci-deploy with a GitHub and a Docker that are pretended. It needs no server, and leaves nothing behind.
# Usage: deploy/test/viv-ci-deploy.sh
set -euo pipefail
cd "$(dirname "$0")/.."

here=$(mktemp -d)
trap 'rm -rf "$here"' EXIT
mkdir -p "$here/bin" "$here/tmp" "$here/opt/andrtc_backend" "$here/opt/viv-node"
# The same script, except where the projects are.
sed "s|^target=.*|target=$here/opt/\$project|" viv-ci-deploy > "$here/viv-ci-deploy"
chmod +x "$here/viv-ci-deploy"

sha() { printf "$1%.0s" {1..40}; }
cat > "$here/bin/curl" <<FAKE
#!/usr/bin/env bash
for url; do :; done
case \$url in
    https://api.github.com/repos/xlagunas/*/compare/master...$(sha a)*) echo '{"status":"identical"}' ;;
    https://api.github.com/repos/xlagunas/*/compare/master...$(sha b)*) echo '{"status":"behind"}' ;;
    https://api.github.com/repos/xlagunas/*/compare/master...$(sha c)*) echo '{"status":"ahead"}' ;;
    https://api.github.com/repos/xlagunas/*/compare/master...$(sha d)*) echo '{"status":"diverged"}' ;;
    https://raw.githubusercontent.com/xlagunas/*/docker-compose.yml) echo "new: \$url" ;;
    *) exit 22 ;;
esac
FAKE
cat > "$here/bin/docker" <<'FAKE'
#!/usr/bin/env bash
echo "docker $APP_TAG $*"
case "$*" in *"$BREAK"*) exit 1 ;; esac
FAKE
# macOS has none.
command -v flock >/dev/null || printf '#!/bin/sh\n' > "$here/bin/flock"
chmod +x "$here/bin/"*

wrong() {
    echo "WRONG: $1" >&2
    exit 1
}

# connect <project> <what is asked for>: as sshd does with a key that is limited.
break=nothing
connect() {
    printed=$(BREAK=$break SSH_ORIGINAL_COMMAND=$2 PATH="$here/bin:$PATH" TMPDIR="$here/tmp" \
        "$here/viv-ci-deploy" "$1" 2>&1 </dev/null)
}
compose() { cat "$here/opt/$1/docker-compose.yml"; }
has() { [[ $printed == *"$1"* ]] || wrong "it does not say: $1, but: $printed"; }

refuses() {
    if connect "$1" "$2"; then wrong "it accepts: $1, $2"; fi
    [[ $printed != *docker* ]] || wrong "it refuses, but has run something: $printed"
    [ "$(compose andrtc_backend)$(compose viv-node)" = oldold ] || wrong "it refuses, but has changed something: $2"
}

echo old > "$here/opt/andrtc_backend/docker-compose.yml"
echo old > "$here/opt/viv-node/docker-compose.yml"
printf 'DB_NAME=viv\nJWT_SECRET=' > "$here/opt/andrtc_backend/.env"
chmod 600 "$here/opt/andrtc_backend/.env"

for project in andrtc_backend viv-node; do
    refuses "$project" ""
    refuses "$project" "id"
    refuses "$project" "deploy"
    refuses "$project" "deploy master"
    refuses "$project" "deploy $(sha a); id"
    refuses "$project" "deploy $(sha a)
id"
    refuses "$project" "deploy $(sha a) $(sha b)"
    refuses "$project" "deploy $(sha c)"
    refuses "$project" "deploy $(sha d)"
    refuses "$project" "deploy $(sha e)"
done
refuses "" "deploy $(sha a)"
refuses "../root" "deploy $(sha a)"

# What works is not replaced if the new images are not there.
break=pull
if connect viv-node "deploy $(sha a)"; then wrong "it goes on without the images"; fi
has "Nothing has changed."
[ "$(compose viv-node)" = old ] || wrong "it has changed the compose file without the images"
break=nothing

connect viv-node "deploy $(sha a)" || wrong "it does not deploy: $printed"
has "docker $(sha a) compose up --detach --remove-orphans --wait"
[ "$(compose viv-node)" = "new: https://raw.githubusercontent.com/xlagunas/viv-node/$(sha a)/docker-compose.yml" ] ||
    wrong "the compose file is not the one of that version"
[ "$(compose andrtc_backend)" = old ] || wrong "it has touched the other project"
[ ! -e "$here/opt/viv-node/.env" ] || wrong "viv-node needs no secrets"

connect andrtc_backend "deploy $(sha b)" || wrong "it does not deploy a version from before: $printed"
env=$(cat "$here/opt/andrtc_backend/.env")
[ "$(grep -cE '^(DB_NAME=viv|JWT_SECRET=.{88}|TURN_SECRET=[0-9a-f]{64})$' <<< "$env")" = 3 ] || wrong "the secrets are not made"
[[ $printed != *"$(sed -n 's/^TURN_SECRET=//p' <<< "$env")"* ]] || wrong "it says a secret"
[ -d "$here/opt/andrtc_backend/firebase" ] || wrong "there is no folder for the Firebase key"
connect andrtc_backend "deploy $(sha a)" || wrong "it does not deploy twice: $printed"
[ "$(cat "$here/opt/andrtc_backend/.env")" = "$env" ] || wrong "it changes secrets that were there"

break="compose up"
if connect viv-node "deploy $(sha b)"; then wrong "it does not say that the version does not work"; fi
has "is not working."
[ -z "$(ls -A "$here/tmp")" ] || wrong "it leaves something behind"
echo "Each key can only deploy what is in master of its project."
