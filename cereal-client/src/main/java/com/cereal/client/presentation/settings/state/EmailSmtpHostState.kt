package com.cereal.client.presentation.settings.state

import com.cereal.client.presentation.view.fields.validator.RequiredStringFieldValidator

class EmailSmtpHostState : TrimmedTextFieldState(validators = listOf(RequiredStringFieldValidator()))
