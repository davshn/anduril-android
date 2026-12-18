const bridge = self.andurilNotifications
if (!bridge || typeof self.Notification === 'function') return
const shown = new Map()
const waiting = []
let permission = ANDURIL_NOTIFICATIONS
let next = 0
const send = (message) => bridge.postMessage(JSON.stringify(message))

class AndurilNotification extends EventTarget {
  constructor(title, options = {}) {
    super()
    this.id = `n${Date.now().toString(36)}-${next++}`
    this.title = String(title)
    this.body = options.body == null ? '' : String(options.body)
    this.tag = options.tag == null ? '' : String(options.tag)
    this.onshow = this.onclick = this.onclose = this.onerror = null
    if (permission !== 'granted') {
      setTimeout(() => this.fire('error'))
      return
    }
    shown.set(this.id, this)
    send({ type: 'show', id: this.id, title: this.title, body: this.body, tag: this.tag })
    setTimeout(() => this.fire('show'))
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
    if (!shown.delete(this.id)) return
    send({ type: 'close', id: this.id })
    this.fire('close')
  }

  fire(type) {
    const event = new Event(type)
    this.dispatchEvent(event)
    const handler = this[`on${type}`]
    if (typeof handler === 'function') handler.call(this, event)
  }
}

bridge.onmessage = (event) => {
  let message
  try {
    message = JSON.parse(event.data)
  } catch {
    return
  }
  if (message?.type === 'refused') {
    const refused = shown.get(message.id)
    if (shown.delete(message.id)) refused.fire('error')
    return
  }
  if (message?.type !== 'permission') return
  permission = message.permission
  waiting.splice(0).forEach((resolve) => resolve(permission))
  window.dispatchEvent(new Event('nod:browser-notifications'))
}

self.andurilNotificationClicked = (id) => shown.get(id)?.fire('click')
Object.defineProperty(self, 'Notification', { value: AndurilNotification, configurable: true, writable: true })
send({ type: 'hello' })
