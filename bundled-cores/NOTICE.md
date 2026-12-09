# Bundled libretro cores — provenance

Nostalgia bundles exactly two PlayStation 1 cores, for arm64-v8a and
armeabi-v7a only. No other systems' cores are included.

## PCSX-ReARMed (GPL-2.0)

`libpcsx_rearmed_libretro_android.so`, taken unchanged from the upstream
LemuroidCores repository (Swordfish90/LemuroidCores), pinned commit
`fee2e824525daa22bcf318f96127fe43fa8a15ad`, path
`lemuroid_core_pcsx_rearmed/src/main/jniLibs/<abi>/`.

- arm64-v8a SHA-256: `1c32c21dcc488889db7556bd0bd11c72219228f8d35d36bc30c640472af21fd3`
- armeabi-v7a SHA-256: `7d2fdd86bc258c13ec1be0b123ba0883192d614fa9a12676552976f0bc71902d`

Source: https://github.com/libretro/pcsx_rearmed

## SwanStation (GPL-3.0)

`libswanstation_libretro_android.so`, taken unchanged from the official
libretro buildbot nightly Android builds
(`buildbot.libretro.com/nightly/android/latest/<abi>/swanstation_libretro_android.so.zip`),
retrieved 2026-12-09, renamed to the `lib*` prefix Lemuroid expects.

- arm64-v8a SHA-256: `71b0f8dc87f75848018b69a4dc5bdf03bc641caa64e190eccce767785f3e2842`
- armeabi-v7a SHA-256: `8324ac748ac8d68303ccd6d2735ba39ab8255207869f3a0035da3fa71479058e`

Source: https://github.com/libretro/swanstation
