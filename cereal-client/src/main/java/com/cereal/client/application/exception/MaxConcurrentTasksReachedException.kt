package com.cereal.client.application.exception

class MaxConcurrentTasksReachedException(
    maxNumberOfConcurrentTasks: Int,
) : CerealException("You can run at most $maxNumberOfConcurrentTasks tasks at the same time.")
