import test from 'node:test'
import assert from 'node:assert/strict'
import { createComposerFocusGuard } from '../src/utils/composerFocus.js'

function fixture({ width = 1200, coarse = false, button = false } = {}) {
  function target() {
    const listeners = new Map()
    return {
      addEventListener(type, fn) { listeners.set(type, fn) },
      removeEventListener(type) { listeners.delete(type) },
      emit(type, event = {}) { listeners.get(type)?.(event) }
    }
  }
  const document = Object.assign(target(), { body: {}, hidden: false, hasFocus: () => true })
  const window = Object.assign(target(), { innerWidth: width, matchMedia: () => ({ matches: coarse }) })
  let focused = 0
  const input = { isConnected: true, disabled: false, readOnly: false, getClientRects: () => [{}],
    focus() { focused++; document.activeElement = input } }
  const submit = {}
  document.activeElement = button ? submit : input
  const guard = createComposerFocusGuard({ input, submit, submitter: button ? submit : undefined, document, window })
  return { document, window, input, submit, guard, focused: () => focused }
}

test('restores desktop focus after Enter or a submit button click', () => {
  for (const button of [false, true]) {
    const f = fixture({ button })
    f.document.activeElement = f.document.body
    f.guard.restore(true)
    assert.equal(f.focused(), 1)
    f.guard.dispose()
  }
})
test('does not steal focus after pointer, keyboard, focus or window navigation', () => {
  for (const action of ['pointer', 'tab', 'focus', 'blur', 'hidden']) {
    const f = fixture()
    if (action === 'pointer') f.document.emit('pointerdown', { target: {} })
    if (action === 'tab') f.document.emit('keydown', { key: 'Tab' })
    if (action === 'focus') f.document.emit('focusin', { target: {} })
    if (action === 'blur') f.window.emit('blur')
    if (action === 'hidden') { f.document.hidden = true; f.document.emit('visibilitychange'); f.document.hidden = false }
    f.guard.restore(true)
    assert.equal(f.focused(), 0, action)
    f.guard.dispose()
  }
})
test('skips mobile, read-only, removed or disallowed composers', () => {
  for (const options of [{ width: 760 }, { coarse: true }]) {
    const f = fixture(options)
    f.guard.restore(true)
    assert.equal(f.focused(), 0)
    f.guard.dispose()
  }
  for (const state of ['readonly', 'removed', 'disallowed', 'hidden']) {
    const f = fixture()
    if (state === 'readonly') f.input.readOnly = true
    if (state === 'removed') f.input.isConnected = false
    if (state === 'hidden') f.input.getClientRects = () => []
    f.guard.restore(state !== 'disallowed')
    assert.equal(f.focused(), 0, state)
    f.guard.dispose()
  }
})
