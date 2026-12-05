package com.cereal.client.domain.model.script

import com.cereal.client.domain.model.exception.InvalidManifestException
import com.cereal.client.domain.model.llm.LlmModelId

data class Manifest(
    val packageName: ScriptPublicIdentifier,
    val name: String,
    val versionCode: Long,
    val instructions: String? = null,
    val supportUrl: String? = null,
    val sdkVersion: String? = null,
    val features: Set<ScriptFeature> = emptySet(),
    /** Model ids the package recommends, in order: the default entry's list. Empty means no recommendation. */
    val recommendedModels: List<LlmModelId> = emptyList(),
) {
    init {
        if (packageName.isBlank()) throw InvalidManifestException("PackageName cannot be blank")
        if (name.isBlank()) throw InvalidManifestException("Name cannot be blank")
        if (versionCode < 0) throw InvalidManifestException("VersionCode cannot be negative")
        requireValidRecommendedModels(recommendedModels, declares(ScriptFeature.LLM), "Package '$packageName'")
    }

    fun declares(feature: ScriptFeature): Boolean = feature in features
}

/**
 * The `recommended_models` rule for a package or one of its scripts ([owner] names which): only with the `llm`
 * feature, no blank, padded or repeated id. Ids aren't checked against any provider: the client can't know which
 * exist. Throws [InvalidManifestException].
 */
fun requireValidRecommendedModels(
    ids: List<LlmModelId>,
    declaresLlm: Boolean,
    owner: String,
) {
    fun reject(reason: String): Nothing = throw InvalidManifestException("Invalid recommended_models in manifest: $owner $reason")
    if (ids.isNotEmpty() && !declaresLlm) reject("recommends models without declaring the llm feature.")
    val seen = mutableSetOf<LlmModelId>()
    ids.forEach { id ->
        if (id.isBlank()) reject("has a blank model id.")
        if (id != id.trim()) reject("has model id '$id' with leading or trailing whitespace.")
        if (!seen.add(id)) reject("lists model id '$id' twice.")
    }
}
