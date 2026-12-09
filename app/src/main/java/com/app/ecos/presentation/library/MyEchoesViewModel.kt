package com.app.ecos.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.core.print.PrintPdfGenerator
import com.app.ecos.core.print.PrintPdfItem
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.repository.TargetMediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class BatchPdfResult(
    val pdfFile: File,
    val totalPhotos: Int,
    val totalPages: Int
)

data class MyEchoesUiState(
    val targets: List<ArTargetMedia> = emptyList(),
    val isLoading: Boolean = true,
    val selectedCopies: Map<String, Int> = emptyMap(),
    val estimatedPages: Int = 0,
    val isGeneratingPdf: Boolean = false,
    val generatedBatchPdf: BatchPdfResult? = null,
    val errorMessage: String? = null
) {
    val totalSelectedPhotos: Int
        get() = selectedCopies.values.sum()

    val hasSelection: Boolean
        get() = totalSelectedPhotos > 0
}

class MyEchoesViewModel(
    private val targetRepository: TargetMediaRepository,
    private val pdfGenerator: PrintPdfGenerator,
    private val createPdfOutputFile: (baseTitle: String) -> File
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyEchoesUiState())
    val uiState: StateFlow<MyEchoesUiState> = _uiState.asStateFlow()

    init {
        observeTargets()
    }

    private fun observeTargets() {
        viewModelScope.launch {
            targetRepository.observeActiveAlbumTargets().collect { allTargets ->
                val userTargets = allTargets.filter { it.targetImage is MediaSource.LocalFile }
                val validIds = userTargets.mapTo(HashSet()) { it.id }

                _uiState.update { state ->
                    val prunedSelection = state.selectedCopies.filterKeys { it in validIds }
                    state.copy(
                        targets = userTargets,
                        isLoading = false,
                        selectedCopies = prunedSelection,
                        estimatedPages = computeEstimatedPages(userTargets, prunedSelection)
                    )
                }
            }
        }
    }

    fun toggleSelection(targetId: String) {
        updateSelection { current ->
            if (current.containsKey(targetId)) {
                current - targetId
            } else {
                current + (targetId to 1)
            }
        }
    }

    fun incrementCopies(targetId: String) {
        updateSelection { current ->
            val next = ((current[targetId] ?: 0) + 1).coerceAtMost(MAX_COPIES_PER_ECHO)
            current + (targetId to next)
        }
    }

    fun decrementCopies(targetId: String) {
        updateSelection { current ->
            val currentCount = current[targetId] ?: return@updateSelection current
            if (currentCount <= 1) {
                current - targetId
            } else {
                current + (targetId to (currentCount - 1))
            }
        }
    }

    fun selectAll() {
        val currentTargets = _uiState.value.targets
        if (currentTargets.isEmpty()) return

        updateSelection { current ->
            currentTargets.associate { target ->
                target.id to (current[target.id] ?: 1)
            }
        }
    }

    fun clearSelection() {
        updateSelection { emptyMap() }
    }

    fun deleteTarget(targetId: String) {
        viewModelScope.launch {
            targetRepository.deleteTarget(targetId)
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            errorMessage = error.localizedMessage
                                ?: "Não foi possível excluir esta foto viva."
                        )
                    }
                }
        }
    }

    fun generateBatchPdf() {
        val snapshot = _uiState.value
        if (snapshot.isGeneratingPdf || !snapshot.hasSelection) return

        val printItems = buildPrintItems(snapshot.targets, snapshot.selectedCopies)
        if (printItems.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Selecione ao menos uma foto válida para imprimir.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingPdf = true,
                    errorMessage = null
                )
            }

            runCatching {
                val baseTitle = if (printItems.size == 1) {
                    printItems.first().title
                } else {
                    "folha_ecos_${printItems.size}_fotos"
                }
                val outputFile = createPdfOutputFile(baseTitle)
                val totalPages = pdfGenerator.estimatePageCount(printItems)
                val pdfFile = pdfGenerator.generateA4Pdf(
                    items = printItems,
                    outputFile = outputFile
                )
                BatchPdfResult(
                    pdfFile = pdfFile,
                    totalPhotos = printItems.size,
                    totalPages = totalPages
                )
            }.onSuccess { result ->
                _uiState.update { state ->
                    state.copy(
                        isGeneratingPdf = false,
                        generatedBatchPdf = result
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    state.copy(
                        isGeneratingPdf = false,
                        errorMessage = error.localizedMessage
                            ?: "Não foi possível gerar o PDF A4 com as fotos selecionadas."
                    )
                }
            }
        }
    }

    fun dismissBatchPdfResult() {
        _uiState.update { it.copy(generatedBatchPdf = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun updateSelection(transform: (Map<String, Int>) -> Map<String, Int>) {
        _uiState.update { state ->
            val updated = transform(state.selectedCopies)
            state.copy(
                selectedCopies = updated,
                estimatedPages = computeEstimatedPages(state.targets, updated),
                errorMessage = null
            )
        }
    }

    private fun computeEstimatedPages(
        targets: List<ArTargetMedia>,
        selectedCopies: Map<String, Int>
    ): Int {
        if (selectedCopies.isEmpty()) return 0
        val items = buildPrintItems(targets, selectedCopies)
        return pdfGenerator.estimatePageCount(items)
    }

    private fun buildPrintItems(
        targets: List<ArTargetMedia>,
        selectedCopies: Map<String, Int>
    ): List<PrintPdfItem> {
        val result = mutableListOf<PrintPdfItem>()
        targets.forEach { target ->
            val copies = selectedCopies[target.id] ?: return@forEach
            val localFile = target.targetImage as? MediaSource.LocalFile ?: return@forEach
            val file = File(localFile.absolutePath)
            if (!file.exists()) return@forEach

            repeat(copies.coerceIn(1, MAX_COPIES_PER_ECHO)) {
                result.add(
                    PrintPdfItem(
                        title = target.title,
                        targetImageFile = file,
                        format = target.format,
                        orientation = target.effectiveOrientation
                    )
                )
            }
        }
        return result
    }

    companion object {
        private const val MAX_COPIES_PER_ECHO = 12

        fun factory(
            targetRepository: TargetMediaRepository,
            pdfGenerator: PrintPdfGenerator,
            createPdfOutputFile: (baseTitle: String) -> File
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(MyEchoesViewModel::class.java)) {
                    "ViewModel desconhecido: ${modelClass.name}"
                }
                return MyEchoesViewModel(
                    targetRepository = targetRepository,
                    pdfGenerator = pdfGenerator,
                    createPdfOutputFile = createPdfOutputFile
                ) as T
            }
        }
    }
}