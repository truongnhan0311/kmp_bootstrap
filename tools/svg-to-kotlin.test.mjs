// node --test tools/*.test.mjs
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { writeFileSync, mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const gen = files => {
  const dir = mkdtempSync(join(tmpdir(), 'svg-'))
  for (const [n, c] of Object.entries(files)) writeFileSync(join(dir, n), c)
  return execFileSync('node', ['tools/svg-to-kotlin.mjs', dir, '--package', 'x.y'], { encoding: 'utf8' })
}

test('one icon per file, PascalCase names, a lookup table by file name', () => {
  const kt = gen({ 'chevron-right.svg': '<svg viewBox="0 0 24 24"><path d="m9 5 7 7-7 7"/></svg>', 'home.svg': '<svg viewBox="0 0 24 24">\n  <path d="M4 10z"/>\n</svg>' })
  assert.match(kt, /val ChevronRight: SvgIcon by lazy/); assert.match(kt, /val Home: SvgIcon by lazy/)
  assert.match(kt, /"chevron-right" to ChevronRight/); assert.match(kt, /package x\.y/)
  assert.match(kt, /<svg viewBox="0 0 24 24"><path d="M4 10z"\/><\/svg>/, 'newlines/extra spaces are compacted')
})

test('a $ is not read as Kotlin string interpolation; names starting with a digit get a prefix', () => {
  const kt = gen({ '24-hours.svg': '<svg viewBox="0 0 24 24"><path d="M0 0" data-x="$a"/></svg>' })
  assert.match(kt, /val Icon24Hours/); assert.ok(kt.includes("${'$'}a"))
})

test('two files mapping to one name, and non-SVG files, are clear errors', () => {
  assert.throws(() => gen({ 'a-b.svg': '<svg/>', 'a_b.svg': '<svg/>' }), /Two files map to the same name AB/)
  assert.throws(() => gen({ 'x.svg': 'not svg' }), /is not an SVG/)
})
