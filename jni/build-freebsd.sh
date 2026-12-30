#!/bin/sh
set -eu

if [ "$(uname -s)" != FreeBSD ]; then
    echo "Build $TARGET_CLASSIFIER on a FreeBSD host (found $(uname -s))" >&2
    exit 1
fi
case "$(uname -m)" in
    amd64) architecture=x86_64 ;;
    arm64) architecture=aarch64 ;;
    *) architecture=$(uname -m) ;;
esac
if [ "$TARGET_CLASSIFIER" != "freebsd-$architecture" ]; then
    echo "Build $TARGET_CLASSIFIER on a matching FreeBSD host (found $architecture)" >&2
    exit 1
fi
# The base system's OpenSSL changes its library version with every major release (libssl.so.30
# on 14, libssl.so.35 on 15), so one library for all of them has to carry its own. The static
# libraries of the base system are not position independent, the ones of the package are.
openssl_root="${OPENSSL_ROOT_DIR:-/usr/local}"
if [ ! -e "$openssl_root/lib/libssl.a" ]; then
    echo "No static OpenSSL in $openssl_root, install one (pkg install openssl) or set OPENSSL_ROOT_DIR" >&2
    exit 1
fi
cmake -S jni -B "build/dockcross/$TARGET_CLASSIFIER/native" \
    -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
    -DCMAKE_BUILD_TYPE="$PROJECT_BUILD_TYPE" \
    -DPROJECT_VERSION="$PROJECT_VERSION" \
    -DOPENSSL_ROOT_DIR="$openssl_root" \
    -DOPENSSL_USE_STATIC_LIBS=ON
cmake --build "build/dockcross/$TARGET_CLASSIFIER/native" \
    --target datachannel-java --parallel "$JOBS"
