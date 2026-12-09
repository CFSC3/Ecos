package com.app.ecos.presentation.albums

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ecos.domain.model.EcosAlbum
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEFAULT_ROOM_SUGGESTIONS = listOf(
    "Sala de Estar",
    "Quarto",
    "Corredor",
    "Viagens"
)

@Composable
fun AlbumsScreen(
    viewModel: AlbumsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var initialCreateName by remember { mutableStateOf("") }
    var albumToRename by remember { mutableStateOf<EcosAlbum?>(null) }
    var albumToDelete by remember { mutableStateOf<EcosAlbum?>(null) }

    BackHandler(enabled = true) {
        if (uiState.qrPassModal != null) {
            viewModel.dismissQrPassModal()
        } else {
            onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AlbumsTopBar(
                onBack = onBack,
                onCreateClick = {
                    initialCreateName = ""
                    showCreateDialog = true
                }
            )

            if (uiState.errorMessage != null) {
                AlbumsErrorBanner(
                    message = uiState.errorMessage!!,
                    onDismiss = viewModel::clearError,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = EcosPalette.AuraCyan)
                    }
                }

                uiState.albums.isEmpty() -> {
                    EmptyAlbumsContent(
                        onCreateAlbum = { suggestedName ->
                            initialCreateName = suggestedName
                            showCreateDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    AlbumsInfoBanner(
                        albumCount = uiState.albums.size,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 6.dp,
                            bottom = 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.albums,
                            key = { it.id }
                        ) { album ->
                            val isActive = album.id == uiState.activeAlbum?.id
                            AlbumCard(
                                album = album,
                                isActive = isActive,
                                isBusy = uiState.isMutating,
                                onSelect = { viewModel.selectAlbum(album.id) },
                                onToggleSharing = { enabled ->
                                    viewModel.setSharingEnabled(album.id, enabled)
                                },
                                onOpenQrPass = { viewModel.openAlbumQrPass(album) },
                                onRename = { albumToRename = album },
                                onRegenerateCode = { viewModel.regenerateShareCode(album.id) },
                                onDelete = { albumToDelete = album }
                            )
                        }
                    }
                }
            }
        }

        val qrModal = uiState.qrPassModal
        if (qrModal != null) {
            AlbumQrPassOverlay(
                state = qrModal,
                onRotatePass = viewModel::rotateQrPass,
                onRevokePass = viewModel::revokeActiveQrPass,
                onDismiss = viewModel::dismissQrPassModal
            )
        }

        if (showCreateDialog) {
            AlbumNameDialog(
                title = "Novo álbum",
                confirmLabel = "Criar álbum",
                initialName = initialCreateName,
                showSuggestions = true,
                onConfirm = { name ->
                    viewModel.createAlbum(name)
                    showCreateDialog = false
                },
                onDismiss = { showCreateDialog = false }
            )
        }

        val renaming = albumToRename
        if (renaming != null) {
            AlbumNameDialog(
                title = "Renomear álbum",
                confirmLabel = "Salvar",
                initialName = renaming.name,
                showSuggestions = false,
                onConfirm = { newName ->
                    viewModel.renameAlbum(renaming.id, newName)
                    albumToRename = null
                },
                onDismiss = { albumToRename = null }
            )
        }

        val deleting = albumToDelete
        if (deleting != null) {
            AlertDialog(
                onDismissRequest = { albumToDelete = null },
                containerColor = EcosPalette.IndigoSurface,
                titleContentColor = EcosPalette.MistWhite,
                textContentColor = EcosPalette.LavenderMuted,
                title = {
                    Text(
                        text = "Excluir álbum?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "O álbum \"${deleting.name}\" e suas fotos registradas nele serão removidos da sua conta na nuvem."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteAlbum(deleting.id)
                            albumToDelete = null
                        }
                    ) {
                        Text(
                            text = "Excluir",
                            color = EcosPalette.ErrorRose,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { albumToDelete = null }) {
                        Text(
                            text = "Cancelar",
                            color = EcosPalette.MistWhite
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun AlbumsTopBar(
    onBack: () -> Unit,
    onCreateClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(EcosPalette.GlassFill)
                .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(50))
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "← Início",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "ÁLBUNS",
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(EcosPalette.ElevatedSurface)
                .border(1.dp, EcosGradients.LivingEcho, RoundedCornerShape(50))
                .clickable(onClick = onCreateClick)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "+ Novo",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.AuraCyan,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AlbumsInfoBanner(
    albumCount: Int,
    modifier: Modifier = Modifier
) {
    val label = if (albumCount == 1) "1 álbum na nuvem" else "$albumCount álbuns na nuvem"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.AuraCyan,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Separe suas fotos por cômodo ou tema e gere um QR Code temporário para amigos e familiares escanearem sem precisar criar conta.",
            style = MaterialTheme.typography.bodySmall,
            color = EcosPalette.LavenderMuted
        )
    }
}

@Composable
private fun AlbumCard(
    album: EcosAlbum,
    isActive: Boolean,
    isBusy: Boolean,
    onSelect: () -> Unit,
    onToggleSharing: (Boolean) -> Unit,
    onOpenQrPass: () -> Unit,
    onRename: () -> Unit,
    onRegenerateCode: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val borderBrush = if (isActive) {
        EcosGradients.LivingEcho
    } else {
        SolidColor(EcosPalette.GlassBorder)
    }
    val photoLabel = when (album.photoCount) {
        0 -> "Sem fotos ainda"
        1 -> "1 foto viva"
        else -> "${album.photoCount} fotos vivas"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isActive) EcosPalette.ElevatedSurface else EcosPalette.IndigoSurface)
            .border(width = if (isActive) 1.5.dp else 1.dp, brush = borderBrush, shape = shape)
            .clickable(onClick = onSelect)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = photoLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.LavenderMuted
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            if (isActive) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(EcosGradients.LivingEcho)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "ATIVO",
                        style = MaterialTheme.typography.labelSmall,
                        color = EcosPalette.DeepNight,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(EcosPalette.DeepNight)
                        .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(50))
                        .clickable(onClick = onSelect)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Usar",
                        style = MaterialTheme.typography.labelSmall,
                        color = EcosPalette.AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(EcosPalette.DeepNight.copy(alpha = 0.7f))
                .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Código: ${album.shareCode.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (album.isSharingEnabled) EcosPalette.AuraCyan else EcosPalette.LavenderMuted,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (album.isSharingEnabled) {
                        "Compartilhamento habilitado"
                    } else {
                        "Compartilhamento pausado"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = EcosPalette.LavenderMuted
                )
            }

            Switch(
                checked = album.isSharingEnabled,
                onCheckedChange = onToggleSharing,
                enabled = !isBusy,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = EcosPalette.DeepNight,
                    checkedTrackColor = EcosPalette.AuraCyan,
                    uncheckedThumbColor = EcosPalette.LavenderMuted,
                    uncheckedTrackColor = EcosPalette.IndigoSurface,
                    uncheckedBorderColor = EcosPalette.GlassBorder
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (album.isSharingEnabled) {
                        EcosGradients.LivingEcho
                    } else {
                        SolidColor(EcosPalette.DeepNight.copy(alpha = 0.65f))
                    }
                )
                .border(
                    width = 1.dp,
                    brush = if (album.isSharingEnabled) {
                        EcosGradients.LivingEcho
                    } else {
                        SolidColor(EcosPalette.GlassBorder)
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(enabled = !isBusy && album.isSharingEnabled, onClick = onOpenQrPass),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (album.isSharingEnabled) {
                    "Gerar QR Code para visitante"
                } else {
                    "Ative o compartilhamento para gerar QR Code"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (album.isSharingEnabled) EcosPalette.DeepNight else EcosPalette.LavenderMuted,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Renomear",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isBusy, onClick = onRename)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )

                Text(
                    text = "Novo código",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.AuraCyan,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isBusy, onClick = onRegenerateCode)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            Text(
                text = "Excluir",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.ErrorRose,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isBusy, onClick = onDelete)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun AlbumQrPassOverlay(
    state: AlbumQrPassModalState,
    onRotatePass: () -> Unit,
    onRevokePass: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var copiedFeedback by remember(state.pass?.passId) { mutableStateOf(false) }

    val expiresLabel = remember(state.pass?.expiresAtMillis) {
        state.pass?.expiresAtMillis?.let { millis ->
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight.copy(alpha = 0.88f))
            .clickable(enabled = false, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.4.dp, EcosGradients.LivingEcho, RoundedCornerShape(26.dp))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "CONVITE DE VISITANTE",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.AuraCyan,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = state.album.name,
                style = MaterialTheme.typography.titleLarge,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (expiresLabel != null) {
                    "Passe temporário válido até $expiresLabel (3 horas). Quem escanear acessa sem criar conta."
                } else {
                    "Preparando passe temporário seguro para visitantes..."
                },
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.LavenderMuted,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .size(236.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = state.qrBitmap
                when {
                    state.isLoading || state.isRevoking -> {
                        CircularProgressIndicator(color = EcosPalette.AuraBlue)
                    }

                    bitmap != null -> {
                        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "QR Code do álbum ${state.album.name}",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        Text(
                            text = "Indisponível",
                            style = MaterialTheme.typography.labelMedium,
                            color = EcosPalette.DeepNight
                        )
                    }
                }
            }

            if (state.pass != null) {
                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(EcosPalette.DeepNight)
                        .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CÓDIGO CURTO",
                        style = MaterialTheme.typography.labelSmall,
                        color = EcosPalette.LavenderMuted,
                        letterSpacing = 1.4.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.pass.shareCode,
                        style = MaterialTheme.typography.headlineSmall,
                        color = EcosPalette.AuraCyan,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.6.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(EcosGradients.LivingEcho)
                            .clickable(enabled = !state.isLoading && !state.isRevoking) {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Código Ecos", state.pass.shareCode)
                                )
                                copiedFeedback = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (copiedFeedback) "Copiado!" else "Copiar código",
                            style = MaterialTheme.typography.labelLarge,
                            color = EcosPalette.DeepNight,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(EcosPalette.ElevatedSurface)
                            .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(14.dp))
                            .clickable(enabled = !state.isLoading && !state.isRevoking) {
                                val message =
                                    "Abra o app Ecos, toque em \"Sou Visitante\" e digite o código ${state.pass.shareCode} para ver as fotos vivas do álbum \"${state.album.name}\"."
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, message)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, "Compartilhar convite Ecos")
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Compartilhar",
                            style = MaterialTheme.typography.labelLarge,
                            color = EcosPalette.MistWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (state.statusMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = EcosPalette.AuraCyan,
                    textAlign = TextAlign.Center
                )
            }

            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = EcosPalette.ErrorRose,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onRotatePass,
                    enabled = !state.isLoading && !state.isRevoking
                ) {
                    Text(
                        text = "Gerar novo QR",
                        color = EcosPalette.AuraCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                TextButton(
                    onClick = onRevokePass,
                    enabled = !state.isLoading && !state.isRevoking && state.pass != null
                ) {
                    Text(
                        text = "Revogar passe",
                        color = EcosPalette.ErrorRose,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            TextButton(onClick = onDismiss) {
                Text(
                    text = "Fechar",
                    color = EcosPalette.LavenderMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyAlbumsContent(
    onCreateAlbum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Crie seu primeiro álbum",
            style = MaterialTheme.typography.headlineSmall,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Organize suas fotos vivas por cômodo ou tema para que o scanner AR carregue apenas as fotos daquele ambiente.",
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DEFAULT_ROOM_SUGGESTIONS.forEach { suggestion ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(EcosPalette.IndigoSurface)
                        .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(50))
                        .clickable { onCreateAlbum(suggestion) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+ $suggestion",
                        style = MaterialTheme.typography.labelMedium,
                        color = EcosPalette.AuraCyan
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(EcosGradients.LivingEcho)
                .clickable { onCreateAlbum("") },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Criar álbum personalizado",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.DeepNight,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    showSuggestions: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val canConfirm = name.trim().isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EcosPalette.IndigoSurface,
        titleContentColor = EcosPalette.MistWhite,
        textContentColor = EcosPalette.LavenderMuted,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    label = { Text("Nome do álbum") },
                    placeholder = { Text("Ex.: Sala de Estar") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EcosPalette.MistWhite,
                        unfocusedTextColor = EcosPalette.MistWhite,
                        focusedBorderColor = EcosPalette.AuraCyan,
                        unfocusedBorderColor = EcosPalette.GlassBorder,
                        focusedLabelColor = EcosPalette.AuraCyan,
                        unfocusedLabelColor = EcosPalette.LavenderMuted,
                        cursorColor = EcosPalette.AuraCyan,
                        focusedContainerColor = EcosPalette.DeepNight,
                        unfocusedContainerColor = EcosPalette.DeepNight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (showSuggestions) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DEFAULT_ROOM_SUGGESTIONS.forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(EcosPalette.ElevatedSurface)
                                    .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(50))
                                    .clickable { name = suggestion }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EcosPalette.LavenderMuted
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canConfirm) onConfirm(name) },
                enabled = canConfirm
            ) {
                Text(
                    text = confirmLabel,
                    color = if (canConfirm) EcosPalette.AuraCyan else EcosPalette.LavenderMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancelar",
                    color = EcosPalette.MistWhite
                )
            }
        }
    )
}

@Composable
private fun AlbumsErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(EcosPalette.ErrorRose.copy(alpha = 0.14f))
            .border(1.dp, EcosPalette.ErrorRose.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = EcosPalette.ErrorRose,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onDismiss) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite
            )
        }
    }
}