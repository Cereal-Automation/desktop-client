package com.cereal.client.application.exception

class ClientUpdateRequiredException(
    val sdkVersion: String,
) : CerealException(
        "This script needs a newer version of Cereal. Update Cereal to use it.",
    )
