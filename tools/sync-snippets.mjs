#!/usr/bin/env node
// Copies `// region: <name>` … `// endregion` blocks from example files (*Examples.kt — compiled and run by the tests) into the .md docs
// at the markers  <!-- snippet: <name> -->  …  <!-- /snippet -->.  So the docs NEVER drift from code that runs.
//   node tools/sync-snippets.mjs          rewrites the docs
//   node tools/sync-snippets.mjs --check  checks only: exit code 1 if the docs drifted (for CI)
import { readFileSync, writeFileSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'

const check = process.argv.includes('--check')
const walk = (dir, out = []) => {
  for (const f of readdirSync(dir)) {
    if (['build', '.git', '.gradle', 'node_modules', '.kotlin'].includes(f)) continue
    const p = join(dir, f)
    statSync(p).isDirectory() ? walk(p, out) : out.push(p)
  }
  return out
}
const files = walk('.')

const snippets = {}
for (const f of files.filter(f => /Examples\.kt$/.test(f))) {
  const lines = readFileSync(f, 'utf8').split('\n')
  let name = null, buf = []
  for (const line of lines) {
    const start = line.match(/^\s*\/\/ region: (\S+)/)
    if (start) { name = start[1]; buf = []; continue }
    if (/^\s*\/\/ endregion/.test(line) && name) {
      const indent = Math.min(...buf.filter(l => l.trim()).map(l => l.match(/^ */)[0].length))
      if (snippets[name]) throw new Error(`duplicate snippet name: ${name}`)
      snippets[name] = buf.map(l => l.slice(Number.isFinite(indent) ? indent : 0)).join('\n').replace(/\s+$/, '')
      name = null; continue
    }
    if (name) buf.push(line)
  }
}

let bad = 0
for (const f of files.filter(f => f.endsWith('.md'))) {
  const src = readFileSync(f, 'utf8')
  const next = src.replace(/<!-- snippet: (\S+) -->[\s\S]*?<!-- \/snippet -->/g, (_, name) => {
    if (!(name in snippets)) { console.error(`${f}: no snippet '${name}'`); bad++; return _ }
    return `<!-- snippet: ${name} -->\n\`\`\`kotlin\n${snippets[name]}\n\`\`\`\n<!-- /snippet -->`
  })
  if (next !== src) { if (check) { console.error(`${f}: out of date with the example code — run node tools/sync-snippets.mjs`); bad++ } else { writeFileSync(f, next); console.log('updated ' + f) } }
}
const used = new Set(files.filter(f => f.endsWith('.md')).flatMap(f => [...readFileSync(f, 'utf8').matchAll(/<!-- snippet: (\S+) -->/g)].map(m => m[1])))
for (const n of Object.keys(snippets)) if (!used.has(n)) console.error(`warning: snippet '${n}' is not used by any doc`)
console.log(`${Object.keys(snippets).length} snippet`)
process.exit(bad ? 1 : 0)
