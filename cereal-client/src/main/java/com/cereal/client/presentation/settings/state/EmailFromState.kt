package com.cereal.client.presentation.settings.state

import com.cereal.client.presentation.view.fields.validator.RequiredStringFieldValidator

class EmailFromState : TrimmedTextFieldState(validators = listOf(RequiredStringFieldValidator(), EmailValidator()))
