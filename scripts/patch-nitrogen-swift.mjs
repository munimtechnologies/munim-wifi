// Nitrogen 0.36.x emits Swift that calls `.map` on std::vector<std::string>
// values. Under Xcode 26's Swift toolchain the CxxRandomAccessCollection
// conformance for that instantiation is unavailable, so `.map` does not
// compile. Rewrite those call sites to an explicit size()/subscript loop
// (direct C++ member imports that need no conformance). Idempotent — run
// after every `nitrogen` codegen.
//
// The same conformance is missing for std::vector<double> and for vectors of
// generated enums, whose getters read `.map({ __item in __item })`; those are
// rewritten too. Vectors of structs compile and are left alone.
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const dir = fileURLToPath(new URL('../nitrogen/generated/ios/swift/', import.meta.url))
const MAP_CALL = /([A-Za-z0-9_.]+)\.map\(\{ __item in String\(__item\) \}\)/g
const HELPER_NAME = '__nitroVectorToStringArray'
const HELPER = `
@inline(__always)
fileprivate func ${HELPER_NAME}(_ __vector: margelo.nitro.munimwifi.bridge.swift.std__vector_std__string_) -> [String] {
  var __result: [String] = []
  let __count = Int(__vector.size())
  __result.reserveCapacity(__count)
  var __index = 0
  while __index < __count {
    __result.append(String(__vector[__index]))
    __index += 1
  }
  return __result
}
`

let patched = 0
for (const name of readdirSync(dir)) {
  if (!name.endsWith('.swift')) continue
  const file = join(dir, name)
  let src = readFileSync(file, 'utf8')
  if (src.includes(HELPER_NAME)) continue
  if (!MAP_CALL.test(src)) continue
  MAP_CALL.lastIndex = 0
  src = src.replace(MAP_CALL, `${HELPER_NAME}($1)`) + HELPER
  writeFileSync(file, src)
  patched++
}
console.log(`patch-nitrogen-swift: rewrote vector<string>.map in ${patched} file(s)`)

const NAMESPACE = 'margelo.nitro.munimwifi.bridge.swift'
const ITEM_MAP = '.map({ __item in __item })'

/** Bridge name of the C++ vector behind `[type]`, or null when `.map` works on it. */
function scalarVector(type) {
  if (type === 'Double') return 'std__vector_double_'
  const file = join(dir, `${type}.swift`)
  const isEnum = existsSync(file) && readFileSync(file, 'utf8').includes('init?(fromString')
  return isEnum ? `std__vector_${type}_` : null
}

let scalars = 0
for (const name of readdirSync(dir)) {
  if (!name.endsWith('.swift')) continue
  const file = join(dir, name)
  const src = readFileSync(file, 'utf8')
  if (!src.includes(ITEM_MAP)) continue
  const helpers = new Map()
  let type = null
  const lines = src.split('\n').map((line) => {
    // The property whose getter the following lines belong to.
    const property = line.match(/^ {2}(?:public final )?var \w+: (?:\[(\w+)\]\??|.*) \{$/)
    if (property) type = property[1] ?? null
    const vector = type && line.includes(ITEM_MAP) ? scalarVector(type) : null
    if (!vector) return line
    const helper = `__nitro${type}VectorToArray`
    helpers.set(
      helper,
      `
@inline(__always)
fileprivate func ${helper}(_ __vector: ${NAMESPACE}.${vector}) -> [${type}] {
  var __result: [${type}] = []
  let __count = Int(__vector.size())
  __result.reserveCapacity(__count)
  var __index = 0
  while __index < __count {
    __result.append(__vector[__index])
    __index += 1
  }
  return __result
}
`
    )
    scalars++
    return line.replace(/([\w.]+)\.map\(\{ __item in __item \}\)/, `${helper}($1)`)
  })
  if (helpers.size > 0) writeFileSync(file, lines.join('\n') + [...helpers.values()].join(''))
}
console.log(`patch-nitrogen-swift: rewrote ${scalars} number and enum vector conversion(s)`)
