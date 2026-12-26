#!/usr/bin/env bash
# Gera o APK final assinado com a chave própria do Muryo.
# A chave fica fora do projeto. "linhagem" prova que ela substitui a chave de teste antiga,
# e assim quem já tem o app instalado atualiza sem perder as opções.
set -euo pipefail
cd "$(dirname "$0")/.."
keys="${MURYO_CHAVES:-$HOME/.config/muryo-launcher}"
signer="$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/apksigner | sort -V | tail -1)"
old=(--ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android)
new=(--ks "$keys/muryo.p12" --ks-key-alias muryo --ks-pass "file:$keys/senha")

if [[ ! -f "$keys/muryo.p12" ]]; then
    if [[ "${1:-}" != --nova-chave ]]; then
        echo "Não achei a chave em $keys." >&2
        echo "Traga de volta a cópia dela: um APK com outra chave não atualiza o app já instalado." >&2
        echo "Para começar do zero, use: scripts/gera-apk.sh --nova-chave" >&2
        exit 1
    fi
    mkdir -p -m 700 "$keys"
    (umask 077 && head -c 24 /dev/urandom | base64 | tr -d '\n' > "$keys/senha")
    keytool -genkeypair -storetype PKCS12 -keystore "$keys/muryo.p12" -storepass:file "$keys/senha" \
        -alias muryo -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Muryo Launcher"
    chmod 600 "$keys/muryo.p12"
fi
[[ -f "$keys/linhagem" ]] || "$signer" rotate --out "$keys/linhagem" --old-signer "${old[@]}" --new-signer "${new[@]}"

[[ "${1:-}" == --nova-chave ]] && shift
scripts/gradle.sh :app:assembleRelease "$@"
version="$(sed -n 's/^val appVersion = "\(.*\)"/\1/p' app/build.gradle.kts)"
apk="app/build/outputs/apk/release/muryo-launcher-$version-release.apk"
"$signer" sign --lineage "$keys/linhagem" "${old[@]}" --next-signer "${new[@]}" "$apk"
"$signer" verify --verbose "$apk" | grep -E '^Verifies|v3'
echo "$apk"
