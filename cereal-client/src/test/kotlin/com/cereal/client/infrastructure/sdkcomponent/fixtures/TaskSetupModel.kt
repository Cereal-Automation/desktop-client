package com.cereal.client.infrastructure.sdkcomponent.fixtures

import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import fixtures.aScriptPackageInstance

/** The one task setup the `provider.llm()` component tests run as. */
const val TASK_SETUP_ID = "setup-1"

/** Stores the task setup [TASK_SETUP_ID] with [model] as its AI model. */
fun InMemoryScriptInstanceRepository.setTaskSetupModel(model: String?) = seed(listOf(aScriptPackageInstance(TASK_SETUP_ID, "com.example.agent").copy(model = model)))
