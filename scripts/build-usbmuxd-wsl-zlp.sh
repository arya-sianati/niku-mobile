#!/usr/bin/env bash
set -euo pipefail

# Build and install an isolated usbmuxd 1.1.1 binary patched to avoid
# 512-byte-aligned bulk transfers (and WSL2 USB/IP ZLP stalls).

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

USBMUXD_VERSION="1.1.1"
USBMUXD_URL="https://github.com/libimobiledevice/usbmuxd/releases/download/${USBMUXD_VERSION}/usbmuxd-${USBMUXD_VERSION}.tar.bz2"
USBMUXD_SHA256="c0ec9700172bf635ccb5bed98daae607d2925c2bc3597f25706ecd9dfbfd2d9e"

PATCH_FILE="$REPO_ROOT/scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch"
PREFIX="${USBMUXD_WSL_PREFIX:-$HOME/.local/opt/usbmuxd-wsl-zlp}"
LOCAL_LIBDIR="$HOME/.local/lib/x86_64-linux-gnu"

die() {
  echo "Error: $*" >&2
  exit 1
}

for cmd in curl tar bzip2 patch apt-get dpkg-deb gcc make sha256sum nproc find ln; do
  command -v "$cmd" >/dev/null 2>&1 || die "Required tool not found: $cmd"
done

[[ -f "$PATCH_FILE" ]] || die "Patch file not found: $PATCH_FILE"
[[ -d "$LOCAL_LIBDIR" ]] || die "Runtime library directory not found: $LOCAL_LIBDIR"

for lib in libplist-2.0.so.4 libimobiledevice-1.0.so.6 libusbmuxd-2.0.so.6; do
  [[ -e "$LOCAL_LIBDIR/$lib" ]] || die "Required runtime library not found: $LOCAL_LIBDIR/$lib"
done

if [[ -e /lib/x86_64-linux-gnu/libusb-1.0.so.0 ]]; then
  LIBUSB_TARGET="/lib/x86_64-linux-gnu/libusb-1.0.so.0"
elif [[ -e "$LOCAL_LIBDIR/libusb-1.0.so.0" ]]; then
  LIBUSB_TARGET="$LOCAL_LIBDIR/libusb-1.0.so.0"
else
  die "Required libusb runtime library not found (checked /lib/x86_64-linux-gnu and $LOCAL_LIBDIR)"
fi

WORKDIR="$(mktemp -d)"
trap 'rm -rf "$WORKDIR"' EXIT

mkdir -p "$WORKDIR/src" "$WORKDIR/deps" "$WORKDIR/sysroot" "$WORKDIR/build"

TARBALL="$WORKDIR/usbmuxd-${USBMUXD_VERSION}.tar.bz2"
echo "Downloading usbmuxd-${USBMUXD_VERSION}.tar.bz2..."
curl -fsSL "$USBMUXD_URL" -o "$TARBALL"
echo "$USBMUXD_SHA256  $TARBALL" | sha256sum -c -

echo "Extracting and patching usbmuxd-${USBMUXD_VERSION}..."
tar -xjf "$TARBALL" -C "$WORKDIR/src"
SRCDIR="$WORKDIR/src/usbmuxd-${USBMUXD_VERSION}"
patch -d "$SRCDIR" -p1 < "$PATCH_FILE"

echo "Staging -dev headers rootlessly..."
(
  cd "$WORKDIR/deps"
  apt-get download libusb-1.0-0-dev libplist-dev libimobiledevice-dev libusbmuxd-dev
)
for deb in "$WORKDIR/deps/"*.deb; do
  dpkg-deb -x "$deb" "$WORKDIR/sysroot"
done

SYSROOT_INCDIR="$WORKDIR/sysroot/usr/include"
SYSROOT_LIBDIR="$WORKDIR/sysroot/usr/lib/x86_64-linux-gnu"

find "$WORKDIR/sysroot" -name '*.a' -delete
ln -sfn "$LOCAL_LIBDIR/libplist-2.0.so.4" "$SYSROOT_LIBDIR/libplist-2.0.so"
ln -sfn "$LOCAL_LIBDIR/libimobiledevice-1.0.so.6" "$SYSROOT_LIBDIR/libimobiledevice-1.0.so"
ln -sfn "$LOCAL_LIBDIR/libusbmuxd-2.0.so.6" "$SYSROOT_LIBDIR/libusbmuxd-2.0.so"
ln -sfn "$LIBUSB_TARGET" "$SYSROOT_LIBDIR/libusb-1.0.so"

echo "Configuring usbmuxd-${USBMUXD_VERSION} (prefix=$PREFIX)..."
cd "$WORKDIR/build"
"$SRCDIR/configure" \
  --prefix="$PREFIX" \
  --with-udevrulesdir="$PREFIX/udev" \
  --without-systemd \
  --with-systemdsystemunitdir=no \
  libusb_CFLAGS="-I$SYSROOT_INCDIR/libusb-1.0" \
  libusb_LIBS="-L$SYSROOT_LIBDIR -lusb-1.0" \
  libplist_CFLAGS="-I$SYSROOT_INCDIR" \
  libplist_LIBS="-L$SYSROOT_LIBDIR -lplist-2.0" \
  libimobiledevice_CFLAGS="-I$SYSROOT_INCDIR" \
  libimobiledevice_LIBS="-L$SYSROOT_LIBDIR -limobiledevice-1.0" \
  LDFLAGS="-Wl,--disable-new-dtags -Wl,-rpath,$HOME/.local/lib/x86_64-linux-gnu"

echo "Compiling and installing into $PREFIX..."
make -j"$(nproc)"
make install

echo "Verifying installed binary with clean environment..."
env -i "$PREFIX/sbin/usbmuxd" -V
echo "Installed: $PREFIX/sbin/usbmuxd"
