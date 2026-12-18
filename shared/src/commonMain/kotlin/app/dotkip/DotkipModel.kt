package app.dotkip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.goquati.qr.DataTooLongException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class UiState(
    val draft: Draft = Draft(),
    val preview: Matrix? = null,
    val problem: Problem? = null,
    val encoding: Boolean = false,
    val scanning: Boolean = false,
    val session: Int = 0,
    val results: List<String> = emptyList(),
    val scanProblem: Problem? = null,
    val importing: Boolean = false,
)

internal class DotkipModel(
    private val encoder: QrEncoder = StandardQr,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val current = MutableStateFlow(UiState())
    val state = current.asStateFlow()
    private var render: Job? = null

    // Multiple fields can change before Compose has rendered the preceding edit.
    fun edit(update: (Draft) -> Draft) {
        val draft = update(current.value.draft)
        render?.cancel()
        current.value = current.value.copy(draft = draft, preview = null, problem = null, encoding = draft.activeValue.isNotEmpty())
        if (draft.activeValue.isEmpty()) return
        render = viewModelScope.launch {
            delay(200)
            val (matrix, error) = withContext(worker) {
                try {
                    // Even an all-numeric version 40 cannot hold more than 7089 digits.
                    if (draft.activeValue.length > 7089) null to Problem.TooLong
                    else draft.payload()?.let { encoder.encode(it) } to draft.validate()
                } catch (_: DataTooLongException) {
                    null to Problem.TooLong
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null to Problem.Encoding
                }
            }
            current.value = current.value.copy(preview = matrix, problem = error, encoding = false)
        }
    }

    fun switch(scan: Boolean) {
        current.value = current.value.run {
            copy(scanning = scan, session = session + 1, results = emptyList(), scanProblem = null, importing = false)
        }
    }

    fun startImport() {
        current.value = current.value.run { copy(importing = true, session = session + 1) }
    }

    fun finish(id: Int, values: List<String>, error: Problem? = null) {
        val s = current.value
        if (!s.scanning || id != s.session || s.results.isNotEmpty()) return
        val readable = values.distinct().filterNot(::unsupported)
        val problem = when {
            error != null -> error
            values.any(::unsupported) -> Problem.Binary
            s.importing && values.isEmpty() -> s.scanProblem // cancelled picker
            else -> null
        }
        current.value = s.copy(session = id + 1, results = readable, scanProblem = problem, importing = false)
    }

    fun choose(value: String) {
        if (value in current.value.results) current.value = current.value.copy(results = listOf(value))
    }
}
