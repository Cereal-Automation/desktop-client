package com.cereal.client.domain.model.exception

import com.cereal.client.application.exception.CerealException

class InvalidScriptConfigurationException(
    message: String = "Some settings for this script aren't valid. Check them and try again.",
) : CerealException(message)
