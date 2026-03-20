# Third-Party Source Policy

`third_party/` contains vendored native source that is imported only from canonical upstreams.

- `speexdsp` is imported from Xiph's official `SpeexDSP-1.2.1` release archive.
- `webrtc_vad` is imported from Chromium WebRTC at commit `2877e294271db8509764d8d291346c80e9edfd9d`.
- Do not edit vendored files by hand.
- Use `scripts/update_third_party.sh` to refresh imports.
- If a local delta is ever required, store it as a patch under `third_party/patches/`.

Every vendored dependency must have:

- a pinned version or commit
- a verified archive checksum
- copied license files
- an entry in `third_party/MANIFEST.toml`
