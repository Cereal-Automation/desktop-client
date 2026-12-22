package com.cereal.client.presentation.view.fields.validator

class DoubleStringFieldValidator : StringFieldValidator {
    override fun validate(value: String?): String? =
        if (value?.toDoubleOrNull() == null) {
            "Enter a number, for example 1.5"
        } else {
            null
        }
}
