package com.cereal.client.application.exception

class LoadScriptException(
    val packageName: String,
) : CerealException("Couldn't open the script file. Reinstall the script from the marketplace.")
