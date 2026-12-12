// The widget's tap: Nod's own microphone button, pressed as soon as the composer shows it, so the recording starts at
// once. The app calls self.andurilStartVoice(); a later call replaces a wait still running.
const WAIT_MS = 15_000
const BUTTON = '.composer-microphone button:not(:disabled)'
let cancel = null

self.andurilStartVoice = () => {
  if (cancel) cancel()
  const press = () => {
    const button = document.querySelector(BUTTON)
    if (!button) return false
    button.click()
    return true
  }
  if (press()) return
  const observer = new MutationObserver(() => {
    if (press()) cancel()
  })
  const timer = setTimeout(() => cancel(), WAIT_MS)
  cancel = () => {
    observer.disconnect()
    clearTimeout(timer)
    cancel = null
  }
  observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['disabled'] })
}
