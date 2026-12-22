package com.cereal.client.presentation.view.fields.validator

class IntStringFieldValidator(
    private val minValue: Int? = null,
    private val maxValue: Int? = null,
) : StringFieldValidator {
    override fun validate(value: String?): String? {
        val intValue = value?.toIntOrNull()
        if (intValue == null) {
            return "Enter a whole number"
        }
        if (minValue != null && intValue < minValue) {
            return "Enter $minValue or higher"
        }
        if (maxValue != null && intValue > maxValue) {
            return "Enter $maxValue or lower"
        }
        return null
    }
}
