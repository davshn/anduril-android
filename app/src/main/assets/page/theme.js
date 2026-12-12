// Light by day and dark by night, as anduril-proxy does, whatever Nod's own setting says: its data-theme on <html>,
// set again whenever Nod changes it, and when the hour turns.
const CHECK_MS = 60_000
const root = document.documentElement
const themeOfHour = (hour) => (hour >= ANDURIL_DAY_START && hour < ANDURIL_DAY_END ? 'light' : 'dark')

function apply() {
  const theme = themeOfHour(new Date().getHours())
  if (root.dataset.theme !== theme) root.dataset.theme = theme
}

new MutationObserver(apply).observe(root, { attributes: true, attributeFilter: ['data-theme'] })
setInterval(apply, CHECK_MS)
document.addEventListener('visibilitychange', apply)
apply()
