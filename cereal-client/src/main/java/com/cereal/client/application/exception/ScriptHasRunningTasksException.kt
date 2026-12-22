package com.cereal.client.application.exception

class ScriptHasRunningTasksException : CerealException("This script has running tasks. Stop them before you uninstall it.")
