#!/bin/bash
# Compila el motor DWG→DXF para el celular (64 y 32 bits). Uso: compilar.sh <carpeta jniLibs>
set -euo pipefail
AQUI=$(cd "$(dirname "$0")" && pwd); mkdir -p "$1"; SAL=$(cd "$1" && pwd)
NDK=${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-$ANDROID_NDK}}
T=${RUNNER_TEMP:-/tmp}/motor; mkdir -p "$T"; R=$T/libredwg
if [ ! -d "$R/.git" ]; then
  git init -q "$R"; git -C "$R" remote add origin https://github.com/LibreDWG/libredwg
  git -C "$R" fetch -q --depth 1 origin 925cdfca87eaa7c3479029c4b491874878f64558; git -C "$R" checkout -q FETCH_HEAD
fi
echo "0.14" > "$R/.version"
CC=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/clang
for A in ${ABIS:-arm64-v8a:aarch64-linux-android26 armeabi-v7a:armv7a-linux-androideabi26}; do
  ABI=${A%%:*}; TR=${A##*:}; B=$T/$ABI
  # en 32 bits hay que leer los números desde posiciones alineadas
  X=""; if [ $ABI = armeabi-v7a ]; then X="-DHAVE_ALIGNED_ACCESS_REQUIRED=1 -mno-unaligned-access"; fi
  cmake -S "$R" -B "$B" -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=$ABI -DANDROID_PLATFORM=26 \
    -DLIBREDWG_LIBONLY=ON -DBUILD_SHARED_LIBS=OFF -DENABLE_LTO=OFF -DLIBREDWG_DISABLE_WRITE=ON -DLIBREDWG_DISABLE_JSON=ON -DDISABLE_WERROR=ON \
    -DCMAKE_BUILD_TYPE=None -DCMAKE_C_FLAGS="-O1 -w -ffunction-sections -fdata-sections $X"
  cmake --build "$B" --target redwg -j4
  mkdir -p "$SAL/$ABI"
  $CC --target=$TR -O1 -w -static -DHAVE_CONFIG_H -I "$B/src" -I "$R/src" -I "$R/include" "$AQUI/conv.c" "$R/src/reedsolomon.c" \
    $(find "$B" -name 'libredwg.a') -lm -Wl,--gc-sections -s -o "$SAL/$ABI/libdwgdxf.so"
  ls -la "$SAL/$ABI"
done
