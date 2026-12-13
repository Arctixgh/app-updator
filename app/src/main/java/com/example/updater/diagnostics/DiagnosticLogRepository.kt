package com.example.updater.diagnostics

import android.util.Log
import com.example.updater.model.DiagnosticEvent
import com.example.updater.model.DiagnosticLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

class DiagnosticLogRepository(private val maxEvents: Int = 100) {
  private val counter = AtomicLong(0L)
  private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
  val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

  fun log(
    category: String,
    level: DiagnosticLevel,
    title: String,
    detail: String,
  ) {
    val event =
      DiagnosticEvent(
        id = counter.incrementAndGet(),
        timestampMillis = System.currentTimeMillis(),
        category = category,
        level = level,
        title = title,
        detail = detail,
      )
    _events.update { current ->
      (listOf(event) + current).take(maxEvents)
    }
    val logMsg = "[$category] $title: $detail"
    when (level) {
      DiagnosticLevel.INFO, DiagnosticLevel.SUCCESS -> Log.i(TAG, logMsg)
      DiagnosticLevel.WARNING -> Log.w(TAG, logMsg)
      DiagnosticLevel.ERROR -> Log.e(TAG, logMsg)
    }
  }

  fun clear() {
    _events.value = emptyList()
  }

  private companion object {
    const val TAG = "RelayHubUpdater"
  }
}
