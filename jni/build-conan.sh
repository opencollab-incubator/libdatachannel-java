#!/bin/sh
set -eu

# Links Conan's OpenSSL in, built from source: the prebuilt package may come from a host with a newer libc.
# Runs as the owner of the checkout, who has to be able to read and remove the output.
export CONAN_HOME="$PWD/build/dockcross/$TARGET_CLASSIFIER/conan"
export HOME="$CONAN_HOME"
build_owner=$(stat -c '%u:%g' jni/generated)
exec setpriv --reuid "${build_owner%:*}" --regid "${build_owner#*:}" --clear-groups \
    sh jni/build-linux.sh \
    "-DCMAKE_PROJECT_TOP_LEVEL_INCLUDES=$PWD/jni/cmake-conan/conan_provider.cmake" \
    "-DCONAN_INSTALL_ARGS=--build=missing;--build=openssl/*" "$@"
