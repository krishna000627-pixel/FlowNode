package com.krishna.flownode.engine

import com.krishna.flownode.model.ExecutionRecord
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object FlowEventBus {
    private val _executions = MutableSharedFlow<ExecutionRecord>(extraBufferCapacity = 16)
    val executions = _executions.asSharedFlow()

    fun emitExecution(record: ExecutionRecord) {
        _executions.tryEmit(record)
    }
}
