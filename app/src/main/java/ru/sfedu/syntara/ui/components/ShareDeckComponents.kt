package ru.sfedu.syntara.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.MultiPartCollectSnapshot
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.data.content.QrCodeHelper
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.ui.theme.LexiTheme

/**
 * Modal bottom sheet for sharing a vocabulary deck via single/multi-part QR codes, PNG image, deep link, or JSON export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareDeckBottomSheet(
    deck: Deck,
    cards: List<WordCard>,
    onDismiss: () -> Unit,
    onExportFullJson: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = LexiTheme.extended
    var noticeMessage by remember { mutableStateOf<String?>(null) }
    var useCompactSingleQr by remember(deck.id, cards.size) { mutableStateOf(false) }
    var activeChunkIndex by remember(deck.id, cards.size) { mutableIntStateOf(0) }

    val qrPackage = remember(deck, cards) {
        runCatching { DeckShareCodec.encodeDeckToQrPackage(deck, cards) }.getOrNull()
    }

    val safeChunkIndex = qrPackage?.chunks?.let {
        activeChunkIndex.coerceIn(0, (it.size - 1).coerceAtLeast(0))
    } ?: 0
    val activeChunk = qrPackage?.chunks?.getOrNull(safeChunkIndex)

    val activeQrPayload: String? = remember(qrPackage, useCompactSingleQr, safeChunkIndex) {
        when {
            qrPackage == null -> null
            useCompactSingleQr && qrPackage.compactSingleQrLink != null -> qrPackage.compactSingleQrLink
            else -> activeChunk?.deepLink ?: qrPackage.fullDeepLink
        }
    }

    val qrBitmap: Bitmap? = remember(activeQrPayload) {
        activeQrPayload?.let { link ->
            runCatching { QrCodeHelper.generateQrBitmap(link, sizePx = 960) }.getOrNull()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Поделиться колодой",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Отсканируйте QR-код камерой или отправьте PNG / полную ссылку другу — все слова колоды импортируются в «Синтара».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DeckIconBadge(iconKey = deck.iconKey, accentHex = deck.accentHex, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deck.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Уровень ${deck.levelTag} • Полная колода (${cards.size} слов)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (qrPackage != null && qrPackage.isMultiPart && qrPackage.compactSingleQrLink != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useCompactSingleQr,
                        onClick = { useCompactSingleQr = false },
                        label = { Text("Полная с примерами (${qrPackage.chunks.size} QR)") }
                    )
                    FilterChip(
                        selected = useCompactSingleQr,
                        onClick = { useCompactSingleQr = true },
                        label = { Text("Все ${qrPackage.totalCards} слов в 1 QR") }
                    )
                }
            }

            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .size(276.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR-код колоды ${deck.title}",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(256.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Не удалось сформировать QR-код. Используйте отправку ссылки или JSON-экспорт.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (qrPackage != null) {
                if (!useCompactSingleQr && qrPackage.isMultiPart && activeChunk != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (safeChunkIndex > 0) activeChunkIndex = safeChunkIndex - 1 },
                                    enabled = safeChunkIndex > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Предыдущая часть")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Часть ${activeChunk.partIndex} из ${activeChunk.totalParts}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Слова ${activeChunk.cardRangeStart}–${activeChunk.cardRangeEnd} из ${qrPackage.totalCards} (с примерами)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (safeChunkIndex < qrPackage.chunks.lastIndex) {
                                            activeChunkIndex = safeChunkIndex + 1
                                        }
                                    },
                                    enabled = safeChunkIndex < qrPackage.chunks.lastIndex
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Следующая часть")
                                }
                            }
                            Text(
                                text = "Отсканируйте части по очереди в «Синтара» — приложение автоматически объединит всю колоду без потерь.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extended.successContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = extended.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (useCompactSingleQr) {
                                    "Все ${qrPackage.totalCards} слов (с IPA и переводом, без примеров) поместились в 1 QR-код."
                                } else {
                                    "Вся колода (${qrPackage.totalCards} слов с примерами) полностью в 1 QR-коде."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = extended.onSuccessContainer
                            )
                        }
                    }
                }
            }

            noticeMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = extended.success,
                    textAlign = TextAlign.Center
                )
            }

            if (qrBitmap != null && qrPackage != null) {
                Button(
                    onClick = {
                        val partNote = if (!useCompactSingleQr && qrPackage.isMultiPart && activeChunk != null) {
                            " (часть ${activeChunk.partIndex}/${activeChunk.totalParts})"
                        } else ""
                        runCatching {
                            QrCodeHelper.shareQrBitmapAsPng(
                                context = context,
                                bitmap = qrBitmap,
                                deckTitle = "${deck.title}$partNote",
                                caption = "QR-код колоды «${deck.title}»$partNote для приложения Синтара"
                            )
                        }.onFailure { err ->
                            noticeMessage = err.message ?: "Не удалось отправить PNG"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (!useCompactSingleQr && qrPackage.isMultiPart && activeChunk != null) {
                            "Отправить QR-код (часть ${activeChunk.partIndex}/${activeChunk.totalParts}, PNG)"
                        } else {
                            "Отправить QR-код картинкой (PNG)"
                        }
                    )
                }
            }

            if (qrPackage != null) {
                FilledTonalButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Колода «${deck.title}» (${deck.levelTag}, ${cards.size} слов) для приложения Синтара:\n${qrPackage.fullDeepLink}"
                            )
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Отправить полную колоду"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Отправить полную ссылку (${cards.size} слов)")
                }

                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Syntara Deck Link", qrPackage.fullDeepLink))
                        noticeMessage = "Полная ссылка syntara:// (${cards.size} слов) скопирована"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Скопировать полную ссылку syntara://")
                }
            }

            if (onExportFullJson != null) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onExportFullJson()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Экспорт полной колоды в JSON")
                }
            }
        }
    }
}

/**
 * Confirmation dialog previewing an imported content pack and tracking multi-part QR assembly progress.
 */
@Composable
fun ImportPackPreviewDialog(
    pack: ParsedContentPack,
    sourceLabel: String = "QR / ссылка",
    multiPartSnapshot: MultiPartCollectSnapshot? = null,
    onScanMorePart: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val extended = LexiTheme.extended
    val firstDeck = pack.decks.firstOrNull()
    val totalCards = pack.decks.sumOf { it.cards.size }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (multiPartSnapshot != null && !multiPartSnapshot.isComplete) {
                    "Сборка колоды (${multiPartSnapshot.receivedParts.size}/${multiPartSnapshot.totalParts})"
                } else {
                    "Импорт колоды"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Источник: $sourceLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (multiPartSnapshot != null) {
                    val complete = multiPartSnapshot.isComplete
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (complete) extended.successContainer else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (complete) {
                                "Все ${multiPartSnapshot.totalParts} части собраны! Полная колода готова к сохранению."
                            } else {
                                "Получены части: ${multiPartSnapshot.receivedParts.joinToString(", ")} из ${multiPartSnapshot.totalParts}. " +
                                    "Осталось отсканировать: ${multiPartSnapshot.missingParts.joinToString(", ")}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (complete) extended.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (firstDeck != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = firstDeck.deck.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        LevelTagChip(level = firstDeck.deck.levelTag)
                    }
                    if (firstDeck.deck.description.isNotBlank()) {
                        Text(
                            text = firstDeck.deck.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "Колод: ${pack.decks.size} • Карточек: $totalCards • Правил: ${pack.grammarTopics.size}",
                    style = MaterialTheme.typography.labelMedium
                )
                val previewWords = firstDeck?.cards?.take(5).orEmpty()
                if (previewWords.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            previewWords.forEach { card ->
                                Text(
                                    text = "• ${card.english} — ${card.russian}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (totalCards > previewWords.size) {
                                Text(
                                    text = "…и ещё ${totalCards - previewWords.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (multiPartSnapshot != null && !multiPartSnapshot.isComplete && onScanMorePart != null) {
                    FilledTonalButton(
                        onClick = onScanMorePart,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Загрузить следующую часть QR")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(
                    if (multiPartSnapshot != null && !multiPartSnapshot.isComplete) {
                        "Сохранить $totalCards слов сейчас"
                    } else {
                        "Добавить в словарь"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    if (multiPartSnapshot != null && !multiPartSnapshot.isComplete) {
                        "Ждать след. часть"
                    } else {
                        "Отмена"
                    }
                )
            }
        }
    )
}
