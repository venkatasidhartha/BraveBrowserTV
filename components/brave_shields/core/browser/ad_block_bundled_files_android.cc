// Copyright (c) 2027 The Brave Authors. All rights reserved.
// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this file,
// You can obtain one at https://mozilla.org/MPL/2.0/.

#include "brave/components/brave_shields/core/browser/ad_block_bundled_files_android.h"

#include <utility>

#include "base/android/apk_assets.h"
#include "base/containers/span.h"
#include "base/files/file.h"
#include "base/files/file_path.h"
#include "base/files/file_util.h"
#include "base/files/important_file_writer.h"
#include "base/files/memory_mapped_file.h"
#include "base/functional/bind.h"
#include "base/logging.h"
#include "base/path_service.h"
#include "base/strings/strcat.h"
#include "base/strings/string_number_conversions.h"
#include "base/task/thread_pool.h"
#include "brave/components/constants/brave_services_key.h"
#include "components/component_updater/component_updater_paths.h"
#include "third_party/zlib/google/compression_utils.h"

namespace brave_shields {

namespace {

constexpr char kBundledFilesDir[] = "BundledAdBlock";
constexpr char kVersionFile[] = "version";
// A gzip file ends with the checksum and the size of its content.
constexpr size_t kGzipTrailerSize = 8;

// Returns the directory of the unpacked file, or an empty path on failure.
base::FilePath UnpackBundledFile(const std::string& component_id,
                                 const std::string& file_name) {
  base::MemoryMappedFile::Region region;
  const int fd = base::android::OpenApkAsset(
      base::StrCat({"assets/adblock_", component_id, ".bin"}), &region);
  base::MemoryMappedFile asset;
  if (fd < 0 || !asset.Initialize(base::File(fd), region) ||
      asset.bytes().size() < kGzipTrailerSize) {
    LOG(ERROR) << "No bundled ad block file for " << component_id;
    return base::FilePath();
  }

  base::FilePath dir;
  if (!base::PathService::Get(component_updater::DIR_COMPONENT_USER, &dir)) {
    return base::FilePath();
  }
  dir = dir.AppendASCII(kBundledFilesDir).AppendASCII(component_id);

  const base::FilePath version_path = dir.AppendASCII(kVersionFile);
  const std::string version =
      base::HexEncode(asset.bytes().last(kGzipTrailerSize));
  std::string unpacked_version;
  if (base::ReadFileToString(version_path, &unpacked_version) &&
      unpacked_version == version) {
    return dir;
  }

  std::string contents;
  if (!compression::GzipUncompress(asset.bytes(), &contents) ||
      !base::CreateDirectory(dir) ||
      !base::ImportantFileWriter::WriteFileAtomically(
          dir.AppendASCII(file_name), contents) ||
      !base::ImportantFileWriter::WriteFileAtomically(version_path, version)) {
    LOG(ERROR) << "Could not unpack the ad block file for " << component_id;
    return base::FilePath();
  }
  return dir;
}

}  // namespace

bool MaybeUseBundledAdBlockFile(const std::string& component_id,
                                const std::string& file_name,
                                OnComponentReadyCallback callback) {
  const std::string services_key = BUILDFLAG(BRAVE_SERVICES_KEY);
  if (!services_key.empty()) {
    return false;
  }
  base::ThreadPool::PostTaskAndReplyWithResult(
      FROM_HERE, {base::MayBlock(), base::TaskPriority::USER_VISIBLE},
      base::BindOnce(&UnpackBundledFile, component_id, file_name),
      base::BindOnce(
          [](OnComponentReadyCallback callback, const base::FilePath& dir) {
            if (!dir.empty()) {
              callback.Run(dir);
            }
          },
          std::move(callback)));
  return true;
}

}  // namespace brave_shields
