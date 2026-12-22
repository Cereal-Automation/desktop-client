package com.cereal.client.presentation.tasks.script.overview

import com.cereal.client.presentation.tasks.script.overview.configuration.ScriptConfigurationViewModel
import com.cereal.client.presentation.view.group.GroupedListViewModel

sealed class ScriptSelectionState {
    sealed class Overview {
        /** Installed scripts not loaded yet: render no placeholder, so opening the dialog doesn't flash one. */
        data object Loading : Overview()

        /** The installed scripts couldn't be loaded; the dialog offers a retry. */
        data object Failed : Overview()

        data object Empty : Overview()

        /** Exactly one script installed: it is auto-selected and the list is hidden. */
        data object Single : Overview()

        class Filled(
            val viewModel: GroupedListViewModel<*>,
        ) : Overview()
    }

    sealed class Config {
        data object None : Config()

        class Selected(
            val scriptConfigurationViewModel: ScriptConfigurationViewModel,
        ) : Config()
    }
}
