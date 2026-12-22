package com.cereal.client.application.exception

class CannotRemoveRunningTaskException : CerealException("Stop a running task first, then lower the number of tasks.")
