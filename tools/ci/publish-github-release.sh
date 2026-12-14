#!/usr/bin/env bash
# Publish unsigned APKs and their checksum to the GitHub release for the tag.
set -euo pipefail

: "${GITHUB_REF_TYPE:?Only tag workflows may publish}"
: "${GITHUB_REF_NAME:?Missing tag name}"
: "${GITHUB_REPOSITORY:?Missing repository name}"
: "${GITHUB_SHA:?Missing commit SHA}"
: "${GH_TOKEN:?Missing GitHub token}"

test "$GITHUB_REF_TYPE" = tag
test -s dist/repidocr-arm64-v8a.apk
test -s dist/repidocr-x86_64.apk
test -s dist/SHA256SUMS
(cd dist && sha256sum --check SHA256SUMS)

cat > dist/release-notes.md <<EOF
RepidOcr Android ${GITHUB_REF_NAME}

- Unsigned APKs for arm64-v8a and x86_64, for Android 8.0 (API 26) and newer.
- Models for Latin and CJK text are bundled for offline inference; see the model notes for language coverage and routing behavior.
- SHA-256 checksum is provided in SHA256SUMS.
- Project license: GNU AGPL v3 only (AGPL-3.0-only); third-party terms apply separately.
- Build checks: native image regression, release assembly, Android test APK compilation, and debug/release lint.
- Device instrumentation is not run by the hosted build.

Commit: ${GITHUB_SHA}
Source: https://github.com/${GITHUB_REPOSITORY}/tree/${GITHUB_SHA}

See the repository README for prerelease limitations and model attribution status.
EOF

if ! gh release view "$GITHUB_REF_NAME" --repo "$GITHUB_REPOSITORY" >/dev/null 2>&1; then
  gh release create "$GITHUB_REF_NAME" \
    --repo "$GITHUB_REPOSITORY" \
    --verify-tag \
    --title "RepidOcr Android $GITHUB_REF_NAME" \
    --notes-file dist/release-notes.md
else
  gh release edit "$GITHUB_REF_NAME" \
    --repo "$GITHUB_REPOSITORY" \
    --title "RepidOcr Android $GITHUB_REF_NAME" \
    --notes-file dist/release-notes.md
fi

gh release upload "$GITHUB_REF_NAME" \
  dist/repidocr-arm64-v8a.apk \
  dist/repidocr-x86_64.apk \
  dist/SHA256SUMS \
  --repo "$GITHUB_REPOSITORY" \
  --clobber
