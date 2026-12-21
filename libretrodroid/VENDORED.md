# Vendored LibretroDroid

This module is a vendored copy of **LibretroDroid 0.14.0**
(tag `0.14.0`, commit `8835c3098514390a271e36983957f7bb5f40abf1`)
from https://github.com/Swordfish90/LibretroDroid, vendored into
Nostalgia on 2026-12-21 (run 49). It was previously consumed as the
JitPack binary `com.github.Swordfish90:LibretroDroid:0.14.0`; it is
now built from source so its HW-render negotiation can be patched.
The public API is unchanged.

License: GPL-3.0 (see `LICENSE` in this directory), same as the
rest of Nostalgia.

Bundled submodules, at the commits pinned by upstream 0.14.0,
pruned to the parts the build uses:

- `src/main/cpp/oboe` — google/oboe @
  `b15f5e39c01a7ada306d959e5129620b145fb8b4` (Apache-2.0, see its
  `LICENSE`); only `CMakeLists.txt`, `include/`, `src/` kept.
- `src/main/cpp/libretro/libretro-common` — libretro/libretro-common
  @ `b0c348ea5543c4d7fb0bc479258aa6988b20c0c9`; only `include/`,
  `vfs/`, `string/`, `encodings/`, `file/`, `time/`, `compat/` kept.

## CryOfAbyssTEAM patches (run 49)

Why: upstream accepted every `RETRO_ENVIRONMENT_SET_HW_RENDER`
context type unchecked, so SwanStation's desktop-OpenGL probe was
accepted and it rendered a black screen on phones. Two companion
defects (GL state left by the core, framebuffer sized from base
geometry) also blocked/cropped the HW picture.

- **Patch A** (`src/main/cpp/environment.cpp`): log the requested
  HW context type/version; accept only OpenGL ES context types
  (`OPENGLES2`/`OPENGLES3`/`OPENGLES_VERSION`), reject desktop GL,
  Vulkan, and everything else so cores fall through to GLES
  probing. This frontend has no Vulkan HW-render path.
- **Patch B** (`src/main/cpp/video.cpp`): reset GL state a HW core
  may leave behind (VAO/buffer/sampler bindings, scissor/blend/
  stencil/cull/polygon-offset/rasterizer-discard, color/depth/
  stencil masks) before the frontend pass. ES3-only entry points
  are runtime-guarded.
- **Patch C** (`src/main/cpp/renderers/es3/framebufferrenderer.*`):
  size the HW framebuffer to the actual frame width/height
  delivered per frame (in-place attachment resize, stable
  framebuffer name, GPU-rejected sizes recorded and not retried
  every frame, previous framebuffer kept on creation failure).

Build changes (`build.gradle`): maven-publish removed,
kotlin-stdlib pinned to the app's Kotlin 2.0.21, ABI filters
aligned with the bundled cores (`arm64-v8a`, `armeabi-v7a`),
unused test dependencies dropped. SDK levels are overridden by
the Nostalgia root build for every subproject.
