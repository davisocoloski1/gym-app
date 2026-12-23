package com.davi.gymapp.reminder.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.reminder.data.MotivationalMessage
import com.davi.gymapp.reminder.data.MotivationalMessagesRepository
import com.davi.gymapp.training.ui.TrainingError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

data class MessagesUiState(
    val account: String? = null,
    val messages: List<MotivationalMessage> = emptyList(),
    val busy: Boolean = false,
    val editable: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class MotivationalMessagesViewModel
    @Inject
    constructor(
        private val repository: MotivationalMessagesRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MessagesUiState())
        val state = _state.asStateFlow()

        fun load(account: String) {
            if (_state.value.busy) return
            _state.value = MessagesUiState(account, repository.cached(account), busy = true)
            viewModelScope.launch {
                try {
                    _state.value = MessagesUiState(account, repository.refresh(account), editable = true)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    _state.value = _state.value.copy(busy = false, error = "Conecte-se à internet para alterar as mensagens.")
                }
            }
        }

        fun save(
            account: String,
            messages: List<MotivationalMessage>,
            onSaved: () -> Unit = {},
        ) {
            val current = _state.value
            if (current.account != account || current.busy || !current.editable) return
            _state.value = current.copy(busy = true, error = null)
            viewModelScope.launch {
                try {
                    _state.value = MessagesUiState(account, repository.save(account, messages), editable = true)
                    onSaved()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // The server may have recorded the change even if its response was lost.
                    _state.value = current.copy(error = "Não foi possível confirmar a alteração. Tente novamente ou atualize a lista.")
                }
            }
        }
    }

@Composable
fun MotivationalMessagesScreen(
    account: String,
    viewModel: MotivationalMessagesViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(account) { viewModel.load(account) }
    val owned = state.takeIf { it.account == account } ?: MessagesUiState()
    val editable = owned.editable && !owned.busy
    var editor by remember(account) { mutableStateOf<MotivationalMessage?>(null) }
    var deleting by remember(account) { mutableStateOf<MotivationalMessage?>(null) }
    var draft by remember(account) { mutableStateOf<List<MotivationalMessage>?>(null) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    val ordered = draft ?: owned.messages
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mensagens motivacionais personalizadas", style = MaterialTheme.typography.headlineSmall)
        Text("Uma mensagem por dia no lembrete de treino. A lista vazia usa as mensagens padrão.")
        Button(
            { editor = MotivationalMessage(UUID.randomUUID().toString(), "") },
            enabled = editable && ordered.size < 15,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Adicionar mensagem")
        }
        Text("${ordered.size}/15 mensagens", style = MaterialTheme.typography.labelLarge)
        TrainingError(owned.error) { viewModel.load(account) }
        if (owned.busy) Text("Aguarde…", style = MaterialTheme.typography.bodySmall)
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(ordered, key = { it.id }) { item ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.text, style = MaterialTheme.typography.bodyLarge)
                            Row {
                                TextButton(onClick = { editor = item }, enabled = editable && draft == null) { Text("Editar") }
                                TextButton(onClick = { deleting = item }, enabled = editable && draft == null) { Text("Excluir") }
                            }
                        }
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "Segure e arraste para reordenar",
                            modifier =
                                Modifier.padding(8.dp).pointerInput(item.id, editable) {
                                    if (!editable) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.id }
                                            if (info != null) {
                                                draft = owned.messages
                                                dragPosition = info.offset + info.size / 2f
                                            }
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            val current = draft
                                            if (current != null) {
                                                dragPosition += amount.y
                                                val viewport = listState.layoutInfo
                                                val target =
                                                    viewport.visibleItemsInfo.minByOrNull {
                                                        abs(
                                                            it.offset + it.size / 2f - dragPosition,
                                                        )
                                                    }
                                                val from = current.indexOfFirst { it.id == item.id }
                                                val to = current.indexOfFirst { it.id == target?.key }
                                                if (from >= 0 && to >= 0 && from != to) {
                                                    draft = current.toMutableList().apply { add(to, removeAt(from)) }
                                                }
                                                val edge = 48.dp.toPx()
                                                val scroll =
                                                    when {
                                                        dragPosition < viewport.viewportStartOffset + edge -> -edge / 3
                                                        dragPosition > viewport.viewportEndOffset - edge -> edge / 3
                                                        else -> 0f
                                                    }
                                                if (scroll != 0f) scope.launch { listState.scrollBy(scroll) }
                                            }
                                        },
                                        onDragEnd = {
                                            val changed = draft
                                            draft = null
                                            if (changed != null && changed != owned.messages) viewModel.save(account, changed)
                                        },
                                        onDragCancel = { draft = null },
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
    editor?.let { item ->
        var input by remember(item.id) { mutableStateOf(item.text) }
        AlertDialog(
            onDismissRequest = { if (!owned.busy) editor = null },
            title = { Text(if (owned.messages.any { it.id == item.id }) "Editar mensagem" else "Adicionar mensagem") },
            text = {
                Column {
                    OutlinedTextField(
                        input,
                        { if (it.codePointCount(0, it.length) <= 200) input = it },
                        label = { Text("Mensagem") },
                        enabled = !owned.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${input.codePointCount(0, input.length)}/200 caracteres")
                    owned.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val updated = item.copy(text = input.trim())
                    val list =
                        if (owned.messages.any { it.id == item.id }) {
                            owned.messages.map { if (it.id == item.id) updated else it }
                        } else {
                            owned.messages + updated
                        }
                    viewModel.save(account, list) { editor = null }
                }, enabled = editable && input.isNotBlank()) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { editor = null }, enabled = !owned.busy) { Text("Cancelar") } },
        )
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!owned.busy) deleting = null },
            title = { Text("Excluir mensagem?") },
            text = { Text(owned.error ?: item.text) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.save(account, owned.messages.filterNot { it.id == item.id }) { deleting = null } },
                    enabled = editable,
                ) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }, enabled = !owned.busy) { Text("Cancelar") } },
        )
    }
}
