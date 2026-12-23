package com.cereal.client.domain.model.app

/** Whether Cereal opens by itself when the user signs in to their computer, as the operating system reports it. */
enum class StartAtSignIn {
    Enabled,
    Disabled,

    /** Turned off, or not yet approved, in the operating system's own startup settings, which win over Cereal's. */
    DisabledBySystem,

    /** This copy of Cereal or this operating system can't do it, such as a dev run or macOS 12. */
    Unavailable,
}
