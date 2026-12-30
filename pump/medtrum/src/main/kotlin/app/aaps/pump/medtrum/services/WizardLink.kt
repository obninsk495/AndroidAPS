package app.aaps.pump.medtrum.services

/** In-memory identity of the handshaking link. Only a subscription after sync marks it ready. */
internal class WizardLink {
    private var serial = 0L
    private var session = 0L
    private var ready = false

    @Synchronized fun begin(serial: Long, session: Long) {
        ready = false
        this.serial = serial
        this.session = session
    }

    @Synchronized fun clear() = begin(0L, 0L)

    @Synchronized fun subscribed() {
        ready = serial != 0L && session != 0L
    }

    @Synchronized fun matches(serial: Long, session: Long): Boolean =
        ready && this.serial == serial && this.session == session
}
