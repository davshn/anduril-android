// Nod loads the account and the chat once and does not ask again after a failure. Each path here counts as stuck when
// a request for it failed and none has loaded since the page did; the app asks self.andurilStuck() when the network
// comes back and loads the page again if it is.
const WATCHED = ['/api/session', '/api/state']
const loaded = new Set()
const failed = new Set()
const nativeFetch = window.fetch

function watchedPath(input) {
  try {
    const url = new URL(input instanceof Request ? input.url : String(input), location.href)
    return url.origin === location.origin && WATCHED.includes(url.pathname) ? url.pathname : null
  } catch {
    return null
  }
}

window.fetch = function (input, init) {
  const result = nativeFetch.apply(this, arguments)
  const path = watchedPath(input)
  if (!path) return result
  result.then(
    () => loaded.add(path),
    (error) => {
      if (error?.name !== 'AbortError') failed.add(path)
    },
  )
  return result
}

self.andurilStuck = () => [...failed].some((path) => !loaded.has(path))
