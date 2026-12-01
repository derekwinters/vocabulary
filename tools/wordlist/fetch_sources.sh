#!/usr/bin/env bash
# Download the pinned upstream word-data sources into tools/wordlist/.cache/
# and verify their checksums. Safe to re-run: verified files are reused.
#
#   Open English WordNet 2024 (LMF XML), CC BY 4.0
#   https://github.com/globalwordnet/english-wordnet
#
# wordfreq data ships inside the pinned Python package (requirements.txt).
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cache="${here}/.cache"
mkdir -p "${cache}"

oewn_url="https://github.com/globalwordnet/english-wordnet/releases/download/2024-edition/english-wordnet-2024.xml.gz"
oewn_file="${cache}/english-wordnet-2024.xml.gz"
oewn_sha256="e1f633b0a93758cae34ea27c44c4dad310a8af2467b155f99dd6673af697e875"

verify() {
  echo "$2  $1" | sha256sum --check --status
}

if [[ -f "${oewn_file}" ]] && verify "${oewn_file}" "${oewn_sha256}"; then
  echo "OEWN 2024 already present and verified: ${oewn_file}"
else
  echo "Downloading ${oewn_url}"
  tmp="$(mktemp "${cache}/oewn.XXXXXX")"
  trap 'rm -f "${tmp}"' EXIT
  curl --fail --location --silent --show-error --retry 3 --output "${tmp}" "${oewn_url}"
  if ! verify "${tmp}" "${oewn_sha256}"; then
    echo "error: checksum mismatch for ${oewn_url}" >&2
    sha256sum "${tmp}" >&2
    exit 1
  fi
  mv "${tmp}" "${oewn_file}"
  trap - EXIT
  echo "Verified ${oewn_file}"
fi
