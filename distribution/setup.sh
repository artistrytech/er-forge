#!/bin/sh
# ER diagram tool - setup (macOS / Linux)
#   ./setup.sh           Download erd-server.jar and index.html
#   ./setup.sh --quiet   No output when already up to date (used by erd.sh)
#
# The version and SHA-256 of each file are pinned in erd.version.
# A file is downloaded from the GitHub release only when it is missing or its
# hash does not match, and is put in place only after the hash of the download matches.
cd "$(dirname "$0")" || exit 1

QUIET=""
if [ "$1" = "--quiet" ]; then
    QUIET=1
fi

fail() {
    for line in "$@"; do
        echo "$line" >&2
    done
    echo "[ERROR] Setup failed. Check the message above." >&2
    exit 1
}

if [ ! -f erd.version ]; then
    fail "[ERROR] erd.version not found in $(pwd)" \
         "        Extract the release ZIP into this directory first."
fi

# value of "key=value" in erd.version (CRLF tolerated)
pin() {
    awk -F= -v k="$1" '$1 == k { sub(/^[^=]*=/, ""); sub(/\r$/, ""); print; exit }' erd.version
}

VERSION=$(pin version)
URL=$(pin url)
if [ -z "$VERSION" ] || [ -z "$URL" ]; then
    fail "[ERROR] erd.version is broken (version / url missing)." \
         "        Extract the release ZIP into this directory again."
fi

if command -v sha256sum >/dev/null 2>&1; then
    HASHER="sha256sum"
elif command -v shasum >/dev/null 2>&1; then
    HASHER="shasum -a 256"
else
    fail "[ERROR] sha256sum or shasum is required."
fi

if command -v curl >/dev/null 2>&1; then
    download() { curl -fsSL --retry 2 -o "$2" "$1"; }
elif command -v wget >/dev/null 2>&1; then
    download() { wget -q -O "$2" "$1"; }
else
    fail "[ERROR] curl or wget is required."
fi

# SHA-256 of $1 in lowercase hex (empty if the file is missing)
sha256() {
    if [ -f "$1" ]; then
        $HASHER "$1" | cut -d' ' -f1 | tr 'A-F' 'a-f'
    fi
}

UPDATED=""
for file in erd-server.jar index.html; do
    want=$(pin "$file" | tr 'A-F' 'a-f')
    if [ -z "$want" ]; then
        fail "[ERROR] erd.version has no hash for $file."
    fi
    if [ "$(sha256 "$file")" = "$want" ]; then
        continue
    fi

    url="$URL/$file"
    tmp="$file.download"
    echo "Downloading $file (ERForge $VERSION) ..."
    echo "  $url"
    rm -f "$tmp"
    if ! download "$url" "$tmp"; then
        rm -f "$tmp"
        fail "[ERROR] Download failed: $url" \
             "        Check the network or proxy settings. Without network access," \
             "        extract the release ZIP of ERForge $VERSION into this directory instead."
    fi
    actual=$(sha256 "$tmp")
    if [ "$actual" != "$want" ]; then
        rm -f "$tmp"
        fail "[ERROR] Checksum mismatch for the downloaded $file. It was discarded." \
             "        expected $want" \
             "        actual   $actual"
    fi
    mv -f "$tmp" "$file" || fail "[ERROR] Could not replace $file."
    UPDATED=1
done

if [ -z "$QUIET" ] || [ -n "$UPDATED" ]; then
    echo "ERForge $VERSION is ready."
fi
