package com.davi.gymapp.training.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.ExerciseFilter
import com.davi.gymapp.training.data.ExerciseWrite
import com.davi.gymapp.training.data.MuscleGroup
import com.davi.gymapp.training.data.MuscleGroupWrite

@Composable
fun CatalogScreen(
    accountId: String,
    managed: Boolean = false,
    forcedCategory: ExerciseCategory? = null,
    onChoose: ((Exercise) -> Unit)? = null,
    viewModel: CatalogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(ExerciseFilter(category = forcedCategory)) }
    var groupSearch by remember { mutableStateOf("") }
    var includeGroupsInactive by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Exercise?>(null) }
    var exerciseToEdit by remember { mutableStateOf<Exercise?>(null) }
    var groupToEdit by remember { mutableStateOf<MuscleGroup?>(null) }
    var showExerciseForm by remember { mutableStateOf(false) }
    var showGroupForm by remember { mutableStateOf(false) }
    var deactivate by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(accountId, managed, forcedCategory) { viewModel.start(accountId, managed, forcedCategory) }
    LaunchedEffect(state.revision) {
        showExerciseForm = false
        showGroupForm = false
        detail = null
    }

    fun reload() {
        viewModel.loadOptions(accountId, managed)
        if (state.groupsMode) {
            viewModel.loadGroups(accountId, groupSearch, includeGroupsInactive)
        } else {
            viewModel.loadExercises(accountId, filter)
        }
    }
    LazyColumn(
        modifier =
            Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag(
                if (state.loading || (forcedCategory != null && state.filter.category != forcedCategory)) {
                    "exercise-catalog-loading"
                } else {
                    "exercise-catalog"
                },
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                Text(
                    if (managed) {
                        "Gerenciar catálogo"
                    } else if (onChoose !=
                        null
                    ) {
                        "Selecionar exercício"
                    } else {
                        "Catálogo de exercícios"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (managed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.loadExercises(accountId, filter) }, enabled = state.groupsMode) { Text("Exercícios") }
                        Button(onClick = {
                            viewModel.loadGroups(accountId, groupSearch, includeGroupsInactive)
                        }, enabled = !state.groupsMode) { Text("Grupos musculares") }
                    }
                }
                if (state.groupsMode) {
                    TrainingField("Buscar grupo muscular", groupSearch, { groupSearch = it }, maxLength = 160)
                    CheckLabel("Incluir inativos", includeGroupsInactive) { includeGroupsInactive = it }
                    Button(onClick = { viewModel.loadGroups(accountId, groupSearch, includeGroupsInactive) }) { Text("Buscar") }
                    Button(onClick = {
                        groupToEdit = null
                        viewModel.clearActionError()
                        showGroupForm = true
                    }) { Text("Novo grupo muscular") }
                } else {
                    TrainingField("Buscar exercício", filter.search, { filter = filter.copy(search = it) }, maxLength = 160)
                    val options = state.groupOptions.filter { managed || it.active }
                    TrainingChoices(
                        "Grupo muscular",
                        options.find { it.id == filter.muscleGroupId }?.name ?: "Todos",
                        listOf(null to "Todos") + options.map { it.id to it.name },
                    ) { filter = filter.copy(muscleGroupId = it) }
                    TrainingChoices(
                        "Tipo de equipamento",
                        filter.equipmentType?.label() ?: "Todos",
                        listOf(null to "Todos") + EquipmentType.entries.map { it to it.label() },
                    ) { filter = filter.copy(equipmentType = it) }
                    TrainingField("Equipamento", filter.equipment, { filter = filter.copy(equipment = it) }, maxLength = 160)
                    if (forcedCategory == null) {
                        TrainingChoices(
                            "Categoria",
                            filter.category?.label() ?: "Todas",
                            listOf(null to "Todas") + ExerciseCategory.entries.map { it to it.label() },
                        ) {
                            filter =
                                filter.copy(category = it)
                        }
                    } else {
                        Text(forcedCategory.label(), style = MaterialTheme.typography.labelLarge)
                    }
                    if (managed) CheckLabel("Incluir inativos", filter.includeInactive) { filter = filter.copy(includeInactive = it) }
                    Button(onClick = { viewModel.loadExercises(accountId, filter) }) { Text("Buscar") }
                    if (managed) {
                        Button(onClick = {
                            exerciseToEdit = null
                            viewModel.clearActionError()
                            showExerciseForm = true
                        }) { Text("Novo exercício") }
                    }
                }
                TrainingError(state.error, ::reload)
                TrainingError(state.actionError)
                if (state.busy) TrainingProgress()
            }
        }
        if (state.groupsMode) {
            items(state.groups, key = { it.id }) { group ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        if (!group.active) Text("Inativo", color = MaterialTheme.colorScheme.error)
                        Row {
                            TextButton(onClick = {
                                groupToEdit = group
                                viewModel.clearActionError()
                                showGroupForm = true
                            }, enabled = !state.busy) { Text("Editar") }
                            if (group.active) {
                                TextButton(onClick = {
                                    deactivate = { viewModel.deactivateGroup(accountId, group.id) }
                                }, enabled = !state.busy) { Text("Desativar") }
                            }
                        }
                    }
                }
            }
        } else {
            items(state.exercises.filter { forcedCategory == null || it.category == forcedCategory }, key = { it.id }) { exercise ->
                OutlinedCard(Modifier.fillMaxWidth().clickable { detail = exercise }) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExerciseIllustration(exercise, Modifier.size(width = 100.dp, height = 56.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${exercise.primary.name} · ${exercise.category.label()} · ${exercise.equipmentType.label()}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (!exercise.active) Text("Inativo", color = MaterialTheme.colorScheme.error)
                            if (onChoose != null && exercise.active) TextButton(onClick = { onChoose(exercise) }) { Text("Selecionar") }
                        }
                    }
                }
            }
        }
        item {
            if (state.loading) TrainingProgress()
            val count = if (state.groupsMode) state.groups.size else state.exercises.size
            if (!state.loading && state.error == null && count == 0) Text("Nenhum registro encontrado.", Modifier.padding(vertical = 12.dp))
            if (count < state.total) {
                TextButton(enabled = !state.loading, onClick = {
                    if (state.groupsMode) {
                        viewModel.loadGroups(accountId, state.groupSearch, state.groupInactive, true)
                    } else {
                        viewModel.loadExercises(accountId, state.filter, true)
                    }
                }) { Text("Mostrar mais") }
            }
        }
    }
    detail?.let { exercise ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(exercise.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExerciseIllustration(exercise, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    if (exercise.imageUrl?.startsWith(IMAGE_BASE_URL) == true) {
                        Text("Vermelho: grupo principal · Laranja: secundários", style = MaterialTheme.typography.bodySmall)
                        Text("Mapas: GV79 e ELABBASSI Hicham (MIT). Poses: Everkinetic / Greg Priday (CC BY-SA 4.0).", style = MaterialTheme.typography.bodySmall)
                        val uriHandler = LocalUriHandler.current
                        TextButton(onClick = {
                            uriHandler.openUri("https://github.com/davisocoloski1/gym-app/blob/main/docs/EXERCISE_IMAGES.md")
                        }) { Text("Créditos e licenças das ilustrações") }
                    }
                    Text("Categoria: ${exercise.category.label()}")
                    Text("Grupo principal: ${exercise.primary.name}")
                    if (exercise.secondary.isNotEmpty()) Text("Grupos secundários: ${exercise.secondary.joinToString { it.name }}")
                    Text("Equipamento: ${exercise.equipmentType.label()}")
                    exercise.equipment?.let { Text(it) }
                    exercise.description?.let { Text(it) }
                    if (!exercise.active) Text("Exercício inativo", color = MaterialTheme.colorScheme.error)
                    if (managed &&
                        exercise.active
                    ) {
                        TextButton(onClick = {
                            detail = null
                            deactivate =
                                { viewModel.deactivateExercise(accountId, exercise.id) }
                        }) { Text("Desativar") }
                    }
                }
            },
            confirmButton = {
                when {
                    managed ->
                        TextButton(onClick = {
                            exerciseToEdit = exercise
                            detail = null
                            viewModel.clearActionError()
                            showExerciseForm =
                                true
                        }) { Text("Editar") }
                    onChoose != null && exercise.active -> TextButton(onClick = { onChoose(exercise) }) { Text("Adicionar ao treino") }
                    else -> TextButton(onClick = { detail = null }) { Text("Fechar") }
                }
            },
            dismissButton = { if (managed || onChoose != null) TextButton(onClick = { detail = null }) { Text("Fechar") } },
        )
    }
    if (showGroupForm) {
        GroupForm(groupToEdit, state.busy, state.actionError, { showGroupForm = false }) {
            viewModel.saveGroup(accountId, groupToEdit?.id, it)
        }
    }
    if (showExerciseForm) {
        ExerciseForm(exerciseToEdit, state.groupOptions, state.busy, state.actionError, { showExerciseForm = false }) {
            viewModel.saveExercise(accountId, exerciseToEdit?.id, it)
        }
    }
    deactivate?.let { action ->
        ConfirmTrainingAction("Desativar registro?", "O registro deixará de estar disponível para novas seleções.", "Desativar", {
            deactivate = null
            action()
        }, { deactivate = null })
    }
}

@Composable
internal fun CheckLabel(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange)
        Text(label)
    }
}

@Composable
private fun GroupForm(
    group: MuscleGroup?,
    busy: Boolean,
    error: String?,
    onClose: () -> Unit,
    onSave: (MuscleGroupWrite) -> Unit,
) {
    var name by remember { mutableStateOf(group?.name.orEmpty()) }
    var active by remember { mutableStateOf(group?.active ?: true) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = {
            Text(
                if (group ==
                    null
                ) {
                    "Novo grupo muscular"
                } else {
                    "Editar grupo muscular"
                },
            )
        },
        text = {
            Column {
                TrainingField("Nome", name, { name = it }, enabled = !busy)
                CheckLabel("Ativo", active) { active = it }
                TrainingError(error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = { onSave(MuscleGroupWrite(name.trim(), active)) }) { Text("Salvar") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun ExerciseForm(
    exercise: Exercise?,
    groups: List<MuscleGroup>,
    busy: Boolean,
    error: String?,
    onClose: () -> Unit,
    onSave: (ExerciseWrite) -> Unit,
) {
    var name by remember { mutableStateOf(exercise?.name.orEmpty()) }
    var category by remember { mutableStateOf(exercise?.category ?: ExerciseCategory.Strength) }
    var equipmentType by remember { mutableStateOf(exercise?.equipmentType ?: EquipmentType.Machine) }
    var equipment by remember { mutableStateOf(exercise?.equipment.orEmpty()) }
    var description by remember { mutableStateOf(exercise?.description.orEmpty()) }
    var image by remember { mutableStateOf(exercise?.imageUrl.orEmpty()) }
    var primaryId by remember { mutableStateOf(exercise?.primary?.id) }
    var secondaryIds by remember { mutableStateOf(exercise?.secondary?.map { it.id }.orEmpty()) }
    var active by remember { mutableStateOf(exercise?.active ?: true) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = {
            Text(
                if (exercise ==
                    null
                ) {
                    "Novo exercício"
                } else {
                    "Editar exercício"
                },
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrainingField("Nome", name, { name = it }, maxLength = 160, enabled = !busy)
                TrainingChoices("Categoria", category.label(), ExerciseCategory.entries.map { it to it.label() }) { category = it }
                TrainingChoices("Tipo de equipamento", equipmentType.label(), EquipmentType.entries.map { it to it.label() }) {
                    equipmentType =
                        it
                }
                TrainingField("Equipamento", equipment, { equipment = it }, maxLength = 160, enabled = !busy)
                TrainingChoices(
                    "Grupo principal",
                    groups.find { it.id == primaryId }?.name ?: exercise?.primary?.name ?: "Selecionar",
                    groups.map { it.id to if (it.active) it.name else "${it.name} (inativo)" },
                ) {
                    primaryId = it
                    secondaryIds =
                        secondaryIds.filterNot { id -> id == it }
                }
                Text("Grupos secundários", style = MaterialTheme.typography.titleSmall)
                groups.filter { it.id != primaryId }.forEach { group ->
                    CheckLabel(if (group.active) group.name else "${group.name} (inativo)", group.id in secondaryIds) { selected ->
                        secondaryIds = if (selected) secondaryIds + group.id else secondaryIds - group.id
                    }
                }
                TrainingField(
                    "Descrição (opcional)",
                    description,
                    { description = it },
                    maxLength = 4000,
                    multiline = true,
                    enabled = !busy,
                )
                TrainingField("URL da imagem (opcional)", image, { image = it }, maxLength = 2083, enabled = !busy)
                CheckLabel("Ativo", active) { active = it }
                TrainingError(error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank() && primaryId != null, onClick = {
                val primary = primaryId ?: return@TextButton
                onSave(
                    ExerciseWrite(
                        name.trim(),
                        primary,
                        secondaryIds,
                        equipmentType,
                        category,
                        equipment.trim().ifEmpty {
                            null
                        },
                        description.trim().ifEmpty { null },
                        image.trim().ifEmpty { null },
                        active,
                    ),
                )
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancelar") } },
    )
}

@Composable
internal fun ExercisePicker(
    accountId: String,
    category: ExerciseCategory,
    onChoose: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                TextButton(onClick = onDismiss, modifier = Modifier.padding(8.dp)) { Text("Voltar ao treino") }
                CatalogScreen(accountId, forcedCategory = category, onChoose = onChoose, viewModel = hiltViewModel(key = "exercise-picker"))
            }
        }
    }
}
