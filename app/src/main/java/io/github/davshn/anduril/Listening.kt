package io.github.davshn.anduril

// Nod's replies reach Android through NodStream, which the foreground service NodListener keeps on Nod's event stream
// while Android lets the app notify. Android 15 takes the network from an app a few seconds after it leaves the screen,
// and Chromium stops Nod's own page soon after, so the app listens for itself.
object Listening {
    const val CHANNEL = "listening"
    const val NOTIFICATION = 2
    const val CHOICES = "nod_choices"
    private const val ENABLED = "enabled"
    private const val MAX_CHOICE = 16

    // The app on screen shows Nod itself, so no notification is needed for what it shows.
    @Volatile
    var onScreen = false

    fun shouldListen(permission: String): Boolean = permission == "granted"

    // `choice` is what Nod's page keeps on this phone for the account: its own notifications, on or off.
    fun shouldNotify(choice: String?, quiet: Boolean, onScreen: Boolean): Boolean = choice == ENABLED && !quiet && !onScreen

    // The choices the page tells, by account, kept only when both look like what Nod writes.
    fun choices(told: Map<String, String>): Map<String, String> =
        told.filter { (account, choice) -> Alerts.isId(account) && choice.length <= MAX_CHOICE && choice.all(Char::isLetter) }
}
