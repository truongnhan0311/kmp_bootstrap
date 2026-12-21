#!/usr/bin/env node
// Lists the public top-level names of a module (functions, classes, objects, vals) so docs can be checked for coverage.
//   node tools/docs-coverage.mjs appkit-hig docs/hig.md     → prints names missing from the doc (exit 1 if any)
import { readFileSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'

const walk = (dir, out = []) => {
  for (const f of readdirSync(dir)) {
    const p = join(dir, f)
    statSync(p).isDirectory() ? walk(p, out) : p.endsWith('.kt') && out.push(p)
  }
  return out
}

// Top-level declarations only (no indentation), skipping private/internal/actual/override.
const DECL = /^(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:public|inline|suspend|data|enum|sealed|abstract|open|value|fun\s+interface|expect)\s+)*(?:fun|val|var|class|object|interface|typealias)\s+(?:<[^>]+>\s+)?(?:[\w.<>?,* ]+\.)?(\w+)/

export function publicNames(module) {
  const names = new Map()
  for (const file of walk(join(module, 'src', 'commonMain'))) {
    for (const line of readFileSync(file, 'utf8').split('\n')) {
      if (/^\s/.test(line) || /^(private|internal|actual|override)\b/.test(line)) continue
      if (/^@Composable\s*$/.test(line)) continue
      const m = line.match(DECL)
      if (m) names.set(m[1], file.split('/').pop())
    }
  }
  return names
}

export function missing(module, docFiles) {
  const text = docFiles.map(f => readFileSync(f, 'utf8')).join('\n')
  return [...publicNames(module)].filter(([n]) => !new RegExp(`\\b${n}\\b`).test(text))
}

if (process.argv[1] && process.argv[1].endsWith('docs-coverage.mjs')) {
  const [module, ...docs] = process.argv.slice(2)
  const list = missing(module, docs)
  for (const [n, f] of list) console.log(`${f}: ${n}`)
  console.log(`${publicNames(module).size} public names, ${list.length} missing`)
  process.exit(list.length ? 1 : 0)
}
