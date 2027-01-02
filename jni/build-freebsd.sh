#!/bin/sh
set -eu

# Cross-compiles against the base system of the oldest supported release, which newer ones stay compatible with.
release=14.4
base_sha256=769f60a6eea2938ad6b7943cfbcc17dfaf7d1f7ba59a32b869a00349302df853
triple=x86_64-unknown-freebsd14

apk add --no-cache clang lld llvm cmake make perl pipx setpriv
export PIPX_BIN_DIR=/usr/local/bin PIPX_HOME=/opt/pipx
pipx install conan

mkdir /sysroot
# Releases move to the archive when their support ends
wget -q -O /base.txz "https://download.freebsd.org/releases/amd64/$release-RELEASE/base.txz" ||
    wget -q -O /base.txz "https://archive.freebsd.org/old-releases/amd64/$release-RELEASE/base.txz"
echo "$base_sha256  /base.txz" | sha256sum -c
tar -xJf /base.txz -C /sysroot ./lib ./usr/lib ./usr/include

for compiler in clang clang++; do
    printf '#!/bin/sh\nexec %s --target=%s --sysroot=/sysroot -fuse-ld=lld -Wno-unused-command-line-argument "$@"\n' \
        "$compiler" "$triple" > "/usr/local/bin/$triple-$compiler"
    chmod +x "/usr/local/bin/$triple-$compiler"
done
# CMake looks for these next to the compiler, by the same prefix
for tool in ar ranlib strip; do
    ln -s "/usr/bin/llvm-$tool" "/usr/local/bin/$triple-llvm-$tool"
done

# The OpenSSL recipe has no FreeBSD target of its own
export CONAN_OPENSSL_CONFIGURATION=BSD-x86_64
exec sh jni/build-conan.sh \
    -DCMAKE_SYSTEM_NAME=FreeBSD \
    -DCMAKE_SYSTEM_PROCESSOR=x86_64 \
    -DCMAKE_SYSROOT=/sysroot \
    -DCMAKE_C_COMPILER="$triple-clang" \
    -DCMAKE_CXX_COMPILER="$triple-clang++"
