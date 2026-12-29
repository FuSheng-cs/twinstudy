#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
icons=App/Assets.xcassets/AppIcon.appiconset
mkdir -p "$icons" build/Payload
echo '{"info":{"author":"xcode","version":1}}' > App/Assets.xcassets/Contents.json
echo '{"images":[{"filename":"Icon.png","idiom":"universal","platform":"ios","size":"1024x1024"}],"info":{"author":"xcode","version":1}}' > "$icons/Contents.json"
sips -z 1024 1024 ../docs/brand/deskmate-icon-512.png --out "$icons/Icon.png"
xcodegen generate
xcodebuild -project Deskmate.xcodeproj -scheme Deskmate -configuration Release \
  -destination 'generic/platform=iOS' -derivedDataPath build/DerivedData \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
cd build
ditto DerivedData/Build/Products/Release-iphoneos/Deskmate.app Payload/Deskmate.app
plutil -lint Payload/Deskmate.app/Info.plist
lipo -verify_arch arm64 Payload/Deskmate.app/Deskmate
ditto -c -k --keepParent --norsrc Payload Deskmate-iOS-unsigned.ipa
unzip -tq Deskmate-iOS-unsigned.ipa
shasum -a 256 Deskmate-iOS-unsigned.ipa > SHA256SUMS.txt
