package com.cereal.client.infrastructure.bootstrap

/** The command line arguments Cereal passes to itself. */
object LaunchArguments {
    /** The operating system started Cereal at sign-in, so its window opens minimized. */
    const val MINIMIZED = "--minimized"

    /** A self-update, or Windows after a Microsoft Store update, started Cereal while the previous version is still closing. */
    const val RELAUNCHED = "--relaunched"
}
