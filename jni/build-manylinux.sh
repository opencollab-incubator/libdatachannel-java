#!/bin/sh
set -eu

# EL8 keeps the glibc requirement at 2.28, but has no OpenSSL 3
dnf install -y -q perl-Digest-SHA perl-IPC-Cmd perl-Time-Piece
pipx install conan
exec sh jni/build-conan.sh
