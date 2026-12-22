package com.cereal.client.application.exception

class ChromeNotInstalledException(
    cause: Throwable? = null,
) : CerealException(
        message =
            "This needs Google Chrome, which we couldn't find on this computer. " +
                "Install Chrome and try again.",
        cause = cause,
    )
