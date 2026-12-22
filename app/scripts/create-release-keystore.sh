#!/bin/sh
# Creates the production signing key once, in config/signing/release (git-ignored), with a random
# password written next to it in keystore.properties. The Android application convention signs
# `release` with it when it is there and leaves the APK unsigned when it is not (Signing.kt).
#
#   scripts/create-release-keystore.sh
#
# Refuses to overwrite: a replaced key can no longer update an installed app. Back the directory up
# outside the repository (a password manager, an encrypted volume) — losing it is unrecoverable.
set -eu
cd "$(dirname "$0")/.."
directory="config/signing/release"
if [ -e "$directory/release.keystore" ]; then
    echo "$directory/release.keystore already exists; not overwriting" >&2
    exit 1
fi
mkdir -p "$directory"
password=$(openssl rand -base64 36 | tr -d '/+=\n' | cut -c1-32)
keytool -genkeypair -v \
    -keystore "$directory/release.keystore" \
    -storetype PKCS12 \
    -alias otto \
    -keyalg RSA -keysize 4096 -validity 10000 \
    -storepass "$password" -keypass "$password" \
    -dname "CN=Otto, O=Thernal, C=AZ"
cat > "$directory/keystore.properties" <<EOF
storeFile=release.keystore
storePassword=$password
keyAlias=otto
keyPassword=$password
EOF
chmod 600 "$directory/release.keystore" "$directory/keystore.properties"
echo "Created $directory — back it up outside the repository."
