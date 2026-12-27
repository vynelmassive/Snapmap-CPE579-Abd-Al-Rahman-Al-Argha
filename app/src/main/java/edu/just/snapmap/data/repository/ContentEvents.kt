package edu.just.snapmap.data.repository

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface ContentEvent {
    data class PoiCreated(val poiId: String) : ContentEvent
    data class PostCreated(val poiId: String) : ContentEvent
}

class ContentEvents {
    private val _events = MutableSharedFlow<ContentEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ContentEvent> = _events.asSharedFlow()

    fun emit(event: ContentEvent) {
        _events.tryEmit(event)
    }
}
