package com.cereal.client.presentation.settings.state

import com.cereal.client.presentation.view.fields.state.StringTextFieldState
import com.cereal.client.presentation.view.fields.validator.StringFieldValidator

/** Drops whitespace pasted around the value before validating it, so it's neither rejected nor saved. */
open class TrimmedTextFieldState(
    validators: List<StringFieldValidator>,
) : StringTextFieldState(validators) {
    override fun validate(): Boolean {
        text = text.trim()
        return super.validate()
    }
}
