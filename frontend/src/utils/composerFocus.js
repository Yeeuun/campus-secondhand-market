// Restore focus only while the user is still working in this composer.
export function createComposerFocusGuard({ input, submit, submitter, document, window }) {
  const desktop = window.innerWidth > 760 && !window.matchMedia?.('(pointer: coarse)').matches
  const isComposerControl = target => target === input || target === submit
  let eligible = Boolean(desktop && input && submit &&
    (isComposerControl(document.activeElement) || submitter === submit))

  function onPointerDown(event) {
    if (!isComposerControl(event.target)) eligible = false
  }
  function onFocusIn(event) {
    // A disabled submit button can leave focus on the document body.
    if (event.target !== document.body && !isComposerControl(event.target)) eligible = false
  }
  function onKeyDown(event) {
    if (event.key === 'Tab') eligible = false
  }
  function cancel() { eligible = false }
  function onVisibilityChange() { if (document.hidden) cancel() }

  if (eligible) {
    document.addEventListener('pointerdown', onPointerDown, true)
    document.addEventListener('focusin', onFocusIn, true)
    document.addEventListener('keydown', onKeyDown, true)
    document.addEventListener('visibilitychange', onVisibilityChange)
    window.addEventListener('blur', cancel)
  }
  return {
    restore(allowed) {
      if (!eligible || !allowed || document.hidden || !document.hasFocus() ||
          !input.isConnected || input.disabled || input.readOnly || !input.getClientRects().length) return
      const active = document.activeElement
      if (active && active !== document.body && !isComposerControl(active)) return
      // Recheck at completion in case the viewport changed during the request.
      if (window.innerWidth <= 760 || window.matchMedia?.('(pointer: coarse)').matches) return
      input.focus({ preventScroll: true })
    },
    dispose() {
      document.removeEventListener('pointerdown', onPointerDown, true)
      document.removeEventListener('focusin', onFocusIn, true)
      document.removeEventListener('keydown', onKeyDown, true)
      document.removeEventListener('visibilitychange', onVisibilityChange)
      window.removeEventListener('blur', cancel)
      eligible = false
    }
  }
}
