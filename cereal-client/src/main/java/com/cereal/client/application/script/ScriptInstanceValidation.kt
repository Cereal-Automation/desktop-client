package com.cereal.client.application.script

import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.presentation.tasks.script.overview.configuration.isValid
import com.cereal.client.presentation.tasks.script.overview.configuration.validate

fun ScriptInstance.hasValidConfiguration(): Boolean = definition.configuration.isValid(configuration)

fun ScriptPackageInstance.hasValidConfiguration(): Boolean =
    entryScript.configuration.isValid(mainConfiguration) &&
        definition.childScripts.all {
            childConfigurations.containsKey(it.key) &&
                it.value.configuration.isValid(
                    childConfigurations.get(
                        key = it.key,
                    )!!,
                )
        }

/**
 * The names of the fields that keep this setup from starting; a child script with no configuration counts by its own
 * name. Empty when the script's own rules fail to run: starting it reports that.
 */
fun ScriptPackageInstance.invalidFieldNames(): List<String> =
    runCatching {
        val childFields =
            definition.childScripts.flatMap { (key, script) ->
                childConfigurations[key]?.let { values -> script.configuration.validate(values).map { it.name } } ?: listOf(script.name)
            }
        (entryScript.configuration.validate(mainConfiguration).map { it.name } + childFields).distinct()
    }.getOrDefault(emptyList())
