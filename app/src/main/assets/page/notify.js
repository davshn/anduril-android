const bridge = self.andurilNotifications
if (!bridge || typeof self.Notification === 'function') return
const waiting = []
let permission = ANDURIL_NOTIFICATIONS
const send = (message) => bridge.postMessage(JSON.stringify(message))
const CHOICE = /^nod\.browser-notifications\.([A-Za-z0-9_-]{1,64})$/

class AndurilNotification extends EventTarget {
  constructor(title, options = {}) {
    super()
    this.title = String(title)
    this.body = options.body == null ? '' : String(options.body)
    this.tag = options.tag == null ? '' : String(options.tag)
    this.onshow = this.onclick = this.onclose = this.onerror = null
    this.closed = false
    setTimeout(() => this.fire(permission === 'granted' ? 'show' : 'error'))
  }

  static get permission() {
    return permission
  }

  static requestPermission(callback) {
    return new Promise((resolve) => {
      waiting.push((answer) => {
        if (typeof callback === 'function') callback(answer)
        resolve(answer)
      })
      send({ type: 'request' })
    })
  }

  close() {
    if (this.closed) return
    this.closed = true
    this.fire('close')
  }

  fire(type) {
    const event = new Event(type)
    this.dispatchEvent(event)
    const handler = this[`on${type}`]
    if (typeof handler === 'function') handler.call(this, event)
  }
}

const tellChoices = () => {
  const choices = {}
  try {
    for (let i = 0; i < localStorage.length; i++) {
      const match = CHOICE.exec(localStorage.key(i) ?? '')
      if (match) choices[match[1]] = String(localStorage.getItem(match[0]))
    }
  } catch {
    return
  }
  send({ type: 'choices', choices })
}

bridge.onmessage = (event) => {
  let message
  try {
    message = JSON.parse(event.data)
  } catch {
    return
  }
  if (message?.type !== 'permission') return
  permission = message.permission
  waiting.splice(0).forEach((resolve) => resolve(permission))
  window.dispatchEvent(new Event('nod:browser-notifications'))
}

Object.defineProperty(self, 'Notification', { value: AndurilNotification, configurable: true, writable: true })
window.addEventListener('nod:browser-notifications', tellChoices)
window.addEventListener('storage', tellChoices)
send({ type: 'hello' })
tellChoices()
