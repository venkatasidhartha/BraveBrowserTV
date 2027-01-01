// Copyright (c) 2027 The Brave Authors. All rights reserved.
// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this file,
// You can obtain one at https://mozilla.org/MPL/2.0/.

// Creates data/ from public sources, like brave-core-crx-packager does.
// Usage: node generate.mjs <dir> <output dir>, where <dir> has:
//   list_catalog.json  from brave/adblock-resources (filter_lists/)
//   resources.json     from brave/adblock-resources (dist/)
//   uBlock/            a checkout of brave/uBlock
//   lists/             <md5 of source URL>.txt from brave/adblock-lists-mirror

import crypto from 'node:crypto'
import fs from 'node:fs'
import path from 'node:path'
import { pathToFileURL } from 'node:url'
import zlib from 'node:zlib'

const CATALOG_ID = 'gkboaolpopklhgplhaaiboijnklogmbc'
const RESOURCES_ID = 'mfddibmblmbccpadfndgakiopmmhebop'

const [input, output] = process.argv.slice(2)
const read = (...p) => fs.readFileSync(path.join(input, ...p), 'utf8')
const load = (...p) =>
  import(pathToFileURL(path.resolve(input, 'uBlock/src/js', ...p)).href)
const write = (id, text) =>
  fs.writeFileSync(
    path.join(output, `adblock_${id}.bin`),
    zlib.gzipSync(text, { level: 9 }),
  )

const TRUE_CONDITIONS = [
  'ext_ublock',
  'env_chromium',
  'cap_user_stylesheet',
  'adguard_ext_chromium',
  'adguard_ext_opera',
]
const UNKNOWN_CONDITIONS = /ext_ubol|env_mobile|env_mv3|[&|()\s]/

// Resolves !#if directives. Rules with an unknown condition are kept.
function preprocess(text, name) {
  const stack = []
  const lines = text.split('\n').filter((raw) => {
    const line = raw.trim()
    const skipping = stack.includes('no')
    const match = line.match(/^!#if (!?)(.*)$/)
    if (match) {
      const [, negate, condition] = match
      if (UNKNOWN_CONDITIONS.test(condition)) {
        stack.push('unknown')
      } else {
        const value = TRUE_CONDITIONS.includes(condition) !== (negate === '!')
        stack.push(value ? 'yes' : 'no')
      }
      return false
    }
    if (line === '!#else') {
      const top = stack.pop()
      stack.push({ yes: 'no', no: 'yes', unknown: 'unknown' }[top])
      return false
    }
    if (line === '!#endif') {
      if (!stack.pop()) throw new Error(`${name}: unexpected !#endif`)
      return false
    }
    return !skipping
  })
  if (stack.length) throw new Error(`${name}: missing !#endif`)
  return lines.join('\n')
}

const catalog = JSON.parse(read('list_catalog.json')).filter(
  (l) =>
    l.default_enabled && (!l.platforms || l.platforms.includes('ANDROID')),
)
for (const entry of catalog) {
  const parts = entry.sources.map(({ url, title }) => {
    const hash = crypto.createHash('md5').update(url).digest('hex')
    const text = preprocess(read('lists', `${hash}.txt`), url)
    // Only Brave's own lists may use Brave's scriptlets.
    return (title || entry.title).startsWith('Brave ')
      ? text
      : text.replace(/^.*\+js\(brave-.*$/gm, '')
  })
  write(entry.list_text_component.component_id, parts.join('\n'))
}
write(CATALOG_ID, JSON.stringify(catalog))

const MIME = {
  css: 'text/css',
  gif: 'image/gif',
  html: 'text/html',
  js: 'application/javascript',
  json: 'application/json',
  mp3: 'audio/mp3',
  mp4: 'video/mp4',
  png: 'image/png',
  txt: 'text/plain',
  xml: 'text/xml',
}
const { default: redirects } = await load('redirect-resources.js')
const { builtinScriptlets } = await load('resources/scriptlets.js')
const resources = []
for (const [name, { alias, params }] of redirects) {
  if (params || name === 'google-ima-dai.js') continue
  const file = path.join(input, 'uBlock/src/web_accessible_resources', name)
  const ext = name.split('.').pop()
  const isText = ['js', 'html', 'txt'].includes(ext)
  const bytes = fs.readFileSync(file)
  const content = isText ? bytes.toString('utf8').replace(/\r/g, '') : bytes
  resources.push({
    name,
    aliases: [alias ?? []].flat(),
    kind: { mime: MIME[ext] ?? 'application/octet-stream' },
    content: Buffer.from(content).toString('base64'),
  })
}
resources.push(...JSON.parse(read('resources.json')))
for (const s of builtinScriptlets) {
  resources.push({
    name: s.name,
    aliases: s.aliases ?? [],
    kind: { mime: 'application/javascript' },
    content: Buffer.from(s.fn.toString()).toString('base64'),
    dependencies: s.dependencies ?? [],
  })
}
write(RESOURCES_ID, JSON.stringify(resources))
console.log(`${catalog.length} lists, ${resources.length} resources`)
