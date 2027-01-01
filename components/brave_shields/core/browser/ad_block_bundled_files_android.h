// Copyright (c) 2027 The Brave Authors. All rights reserved.
// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this file,
// You can obtain one at https://mozilla.org/MPL/2.0/.

#ifndef BRAVE_COMPONENTS_BRAVE_SHIELDS_CORE_BROWSER_AD_BLOCK_BUNDLED_FILES_ANDROID_H_
#define BRAVE_COMPONENTS_BRAVE_SHIELDS_CORE_BROWSER_AD_BLOCK_BUNDLED_FILES_ANDROID_H_

#include <string>

#include "brave/components/brave_shields/core/browser/ad_block_component_installer.h"

namespace brave_shields {

// Builds without a Brave services key can't download ad block components. They
// use the copy inside the APK instead. Returns false if the component should be
// downloaded as usual. Otherwise `callback` runs with the directory that holds
// `file_name`, unless the APK has no copy of this component.
bool MaybeUseBundledAdBlockFile(const std::string& component_id,
                                const std::string& file_name,
                                OnComponentReadyCallback callback);

}  // namespace brave_shields

#endif  // BRAVE_COMPONENTS_BRAVE_SHIELDS_CORE_BROWSER_AD_BLOCK_BUNDLED_FILES_ANDROID_H_
