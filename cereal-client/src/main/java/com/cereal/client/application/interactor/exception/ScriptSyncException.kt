package com.cereal.client.application.interactor.exception

import com.cereal.client.application.exception.CerealException

class ScriptSyncException(
    val exceptions: Map<String, Exception>,
) : CerealException("Couldn't update some scripts. Try again.") {
    override fun toString(): String {
        val stringBuilder = StringBuilder("Couldn't update these scripts:")
        exceptions.forEach {
            stringBuilder.append("\n- ${it.key}")
        }
        return stringBuilder.toString()
    }
}
