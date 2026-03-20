#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "${TMP_DIR}"' EXIT

SPEEX_VERSION="1.2.1"
SPEEX_ARCHIVE_URL="https://downloads.xiph.org/releases/speex/speexdsp-${SPEEX_VERSION}.tar.gz"
SPEEX_ARCHIVE_SHA256="8c777343e4a6399569c72abc38a95b24db56882c83dbdb6c6424a5f4aeb54d3d"

WEBRTC_COMMIT="2877e294271db8509764d8d291346c80e9edfd9d"
WEBRTC_ARCHIVE_URL="https://webrtc.googlesource.com/src/+archive/${WEBRTC_COMMIT}.tar.gz"
WEBRTC_EXPORTED_TREE_SHA256="c282ee8be15c2ddfff5d16682d66f6ba153a6e9b2bb27d7f3f9898581302651c"

SPEEX_FILES=(
  "include/speex/speex_resampler.h"
  "libspeexdsp/arch.h"
  "libspeexdsp/resample.c"
)

WEBRTC_FILES=(
  "common_audio/signal_processing/complex_bit_reverse.c"
  "common_audio/signal_processing/complex_fft.c"
  "common_audio/signal_processing/complex_fft_tables.h"
  "common_audio/signal_processing/cross_correlation.c"
  "common_audio/signal_processing/division_operations.c"
  "common_audio/signal_processing/downsample_fast.c"
  "common_audio/signal_processing/energy.c"
  "common_audio/signal_processing/get_scaling_square.c"
  "common_audio/signal_processing/include/real_fft.h"
  "common_audio/signal_processing/include/signal_processing_library.h"
  "common_audio/signal_processing/include/spl_inl.h"
  "common_audio/signal_processing/min_max_operations.c"
  "common_audio/signal_processing/real_fft.c"
  "common_audio/signal_processing/resample_48khz.c"
  "common_audio/signal_processing/resample_by_2_internal.c"
  "common_audio/signal_processing/resample_by_2_internal.h"
  "common_audio/signal_processing/resample_fractional.c"
  "common_audio/signal_processing/spl_init.c"
  "common_audio/signal_processing/spl_inl.c"
  "common_audio/signal_processing/vector_scaling_operations.c"
  "common_audio/third_party/spl_sqrt_floor/spl_sqrt_floor.c"
  "common_audio/third_party/spl_sqrt_floor/spl_sqrt_floor.h"
  "common_audio/vad/include/webrtc_vad.h"
  "common_audio/vad/vad_core.c"
  "common_audio/vad/vad_core.h"
  "common_audio/vad/vad_filterbank.c"
  "common_audio/vad/vad_filterbank.h"
  "common_audio/vad/vad_gmm.c"
  "common_audio/vad/vad_gmm.h"
  "common_audio/vad/vad_sp.c"
  "common_audio/vad/vad_sp.h"
  "common_audio/vad/webrtc_vad.c"
  "rtc_base/compile_assert_c.h"
  "rtc_base/system/arch.h"
)

download_archive() {
  local url="$1"
  local destination="$2"
  curl -L --fail --silent --show-error "${url}" -o "${destination}"
}

verify_archive() {
  local archive_path="$1"
  local expected_sha256="$2"
  printf '%s  %s\n' "${expected_sha256}" "${archive_path}" | sha256sum -c -
}

verify_tree_hash() {
  local destination_root="$1"
  local expected_sha256="$2"
  local actual_sha256
  actual_sha256="$(
    cd "${destination_root}" &&
      find . -type f | sort | xargs sha256sum | sha256sum | awk '{print $1}'
  )"
  if [[ "${actual_sha256}" != "${expected_sha256}" ]]; then
    echo "tree checksum mismatch for ${destination_root}" >&2
    echo "expected: ${expected_sha256}" >&2
    echo "actual:   ${actual_sha256}" >&2
    exit 1
  fi
}

copy_from_archive() {
  local archive_path="$1"
  local source_path="$2"
  local destination_path="$3"
  mkdir -p "$(dirname "${destination_path}")"
  tar -xOf "${archive_path}" "${source_path}" > "${destination_path}"
}

assert_tree() {
  local destination_root="$1"
  shift
  local expected_file
  local expected_list="${TMP_DIR}/expected.list"
  local actual_list="${TMP_DIR}/actual.list"
  : > "${expected_list}"
  for expected_file in "$@"; do
    printf '%s\n' "${expected_file}" >> "${expected_list}"
  done
  sort -o "${expected_list}" "${expected_list}"
  find "${destination_root}" -type f | sed "s#^${destination_root}/##" | sort > "${actual_list}"
  diff -u "${expected_list}" "${actual_list}"
}

apply_patches() {
  local patch_root="$1"
  if [[ -d "${patch_root}" ]]; then
    while IFS= read -r patch_file; do
      git -C "${ROOT_DIR}" apply "${patch_file}"
    done < <(find "${patch_root}" -type f -name '*.patch' | sort)
  fi
}

import_speexdsp() {
  local archive_path="${TMP_DIR}/speexdsp-${SPEEX_VERSION}.tar.gz"
  local destination_root="${ROOT_DIR}/third_party/speexdsp"
  rm -rf "${destination_root}"

  download_archive "${SPEEX_ARCHIVE_URL}" "${archive_path}"
  verify_archive "${archive_path}" "${SPEEX_ARCHIVE_SHA256}"

  local relative_path
  for relative_path in "${SPEEX_FILES[@]}"; do
    copy_from_archive "${archive_path}" "speexdsp-${SPEEX_VERSION}/${relative_path}" \
      "${destination_root}/${relative_path}"
  done
  copy_from_archive "${archive_path}" "speexdsp-${SPEEX_VERSION}/COPYING" \
    "${destination_root}/licenses/COPYING"

  assert_tree "${destination_root}" \
    "${SPEEX_FILES[@]}" \
    "licenses/COPYING"
  apply_patches "${ROOT_DIR}/third_party/patches/speexdsp"
}

import_webrtc_vad() {
  local archive_path="${TMP_DIR}/webrtc-${WEBRTC_COMMIT}.tar.gz"
  local destination_root="${ROOT_DIR}/third_party/webrtc_vad"
  rm -rf "${destination_root}"

  download_archive "${WEBRTC_ARCHIVE_URL}" "${archive_path}"

  local relative_path
  for relative_path in "${WEBRTC_FILES[@]}"; do
    copy_from_archive "${archive_path}" "${relative_path}" \
      "${destination_root}/${relative_path}"
  done
  copy_from_archive "${archive_path}" "AUTHORS" "${destination_root}/licenses/AUTHORS"
  copy_from_archive "${archive_path}" "LICENSE" "${destination_root}/licenses/LICENSE"
  copy_from_archive "${archive_path}" "PATENTS" "${destination_root}/licenses/PATENTS"
  copy_from_archive "${archive_path}" \
    "common_audio/third_party/spl_sqrt_floor/LICENSE" \
    "${destination_root}/licenses/spl_sqrt_floor.LICENSE"

  assert_tree "${destination_root}" \
    "${WEBRTC_FILES[@]}" \
    "licenses/AUTHORS" \
    "licenses/LICENSE" \
    "licenses/PATENTS" \
    "licenses/spl_sqrt_floor.LICENSE"
  verify_tree_hash "${destination_root}" "${WEBRTC_EXPORTED_TREE_SHA256}"
  apply_patches "${ROOT_DIR}/third_party/patches/webrtc_vad"
}

main() {
  local target="${1:-all}"
  case "${target}" in
    all)
      import_speexdsp
      import_webrtc_vad
      ;;
    speexdsp)
      import_speexdsp
      ;;
    webrtc_vad)
      import_webrtc_vad
      ;;
    *)
      echo "Usage: $0 [all|speexdsp|webrtc_vad]" >&2
      exit 1
      ;;
  esac
}

main "$@"
