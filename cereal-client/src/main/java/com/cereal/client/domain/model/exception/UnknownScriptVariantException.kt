package com.cereal.client.domain.model.exception

import com.cereal.client.application.exception.CerealException

/** A task names a variant its installed script doesn't have, or names none in a script that only has variants. */
class UnknownScriptVariantException(
    variantId: String?,
) : CerealException(
        if (variantId == null) {
            "This task setup has no workflow selected. Create a new task setup instead."
        } else {
            "The workflow '$variantId' is no longer part of this script. Create a new task setup instead."
        },
    )
