#!/bin/bash
# Copyright (c) 2027 The Brave Authors. All rights reserved.
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this file,
# You can obtain one at https://mozilla.org/MPL/2.0/.

# Builds the Android TV APK, or only the targets given as arguments.
# Finished steps are kept, so it can be run again after an interruption.
set -e
cd "$(dirname "$0")/../.."

ARGS=(--target_os=android --target_arch=arm --target_android_output_format=apk
  --gn=symbol_level:0 --gn=blink_symbol_level:0 --gn=v8_symbol_level:0
  --gn=dcheck_always_on:false --gn=enable_java_asserts:false
  --gn=android_static_analysis:off --gn=disable_android_lint:true)
# Number of local build steps run at once. Lower it if memory runs out.
export SISO_LIMITS="${SISO_LIMITS:-local=7}"
# Bundling the Wallet page needs more memory than Node allows by default.
export NODE_OPTIONS="${NODE_OPTIONS:---max-old-space-size=4096}"

build() {
  nice -n 10 pnpm run build Static "${ARGS[@]}" --no-quiet "$@"
}

if [ $# -gt 0 ]; then
  for target in "$@"; do build --target="$target"; done
  exit
fi
# The Wallet page is built alone first because of the memory it needs.
build --target=brave/components/brave_wallet_ui/page:brave_wallet_page_ui
build
echo "APK: $(cd .. && pwd)/out/android_Static_arm/apks/BraveMonoarm.apk"
