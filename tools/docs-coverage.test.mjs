// Every public name of the UI modules must appear in its doc page, so nobody has to read the source to find a component.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { missing, publicNames } from './docs-coverage.mjs'

for (const [module, doc] of [['appkit-ui', 'docs/ui.md'], ['appkit-hig', 'docs/hig.md']]) {
  test(`${module}: every public name is documented in ${doc}`, () => {
    assert.ok(publicNames(module).size > 50, 'the scanner found almost nothing: is the pattern broken?')
    assert.deepEqual(missing(module, [doc]).map(([n, f]) => `${f}: ${n}`), [])
  })
}

test('the scanner sees a new public function and ignores private ones', () => {
  const names = publicNames('appkit-hig')
  assert.ok(names.has('HigButton') && names.has('GlassSurface') && names.has('HigLogic'))
  assert.ok(!names.has('drawRim'), 'private functions are not public API')
})
