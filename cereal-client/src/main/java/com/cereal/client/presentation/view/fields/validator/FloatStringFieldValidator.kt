package com.cereal.client.presentation.view.fields.validator

class FloatStringFieldValidator : StringFieldValidator {
    override fun validate(value: String?): String? =
        if (value?.toFloatOrNull() == null) {
            "Enter a number, for example 1.5"
        } else {
            null
        }
}
