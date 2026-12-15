#!/bin/bash
# Build DMG with Applications symlink for macOS
# This script runs after tauri build to create a proper DMG with Applications symlink

set -e

APP_NAME="Spitify"
VERSION="5.6.3"
DMG_NAME="Spitify-v${VERSION}-macos-universal.dmg"
APP_PATH="target/universal-apple-darwin/release/bundle/dmg/${APP_NAME}.app"
DMG_PATH="target/universal-apple-darwin/release/bundle/dmg/${DMG_NAME}"
VOLUME_NAME="Spitify v${VERSION}"

echo "Creating DMG with Applications symlink..."

# Create a temporary directory for DMG contents
TEMP_DIR=$(mktemp -d)
trap "rm -rf ${TEMP_DIR}" EXIT

# Copy the app
cp -R "${APP_PATH}" "${TEMP_DIR}/"

# Create Applications symlink
ln -s /Applications "${TEMP_DIR}/Applications"

# Create DMG
hdiutil create \
  -volname "${VOLUME_NAME}" \
  -srcfolder "${TEMP_DIR}" \
  -ov \
  -format UDZO \
  "${DMG_PATH}"

echo "DMG created at: ${DMG_PATH}"
echo "Verifying DMG..."
hdiutil verify "${DMG_PATH}"

# Verify the app inside DMG
hdiutil attach "${DMG_PATH}" -mountpoint /Volumes/Spitify -nobrowse -readonly
codesign --verify --deep --strict --verbose=2 /Volumes/Spitify/Spitify.app
hdiutil detach /Volumes/Spitify

echo "DMG created and verified successfully: ${DMG_PATH}"