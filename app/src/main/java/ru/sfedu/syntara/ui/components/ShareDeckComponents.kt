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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.data.content.QrCodeHelper
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.ui.theme.LexiTheme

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
    var copiedNotice by remember { mutableStateOf(false) }

    val shareResult = remember(deck, cards) {
        runCatching { DeckShareCodec.encodeDeckToDeepLink(deck, cards) }.getOrNull()
    }
    val qrBitmap: Bitmap? = remember(shareResult?.deepLink) {
        shareResult?.deepLink?.let { link ->
            runCatching { QrCodeHelper.generateQrBitmap(link, sizePx = 640) }.getOrNull()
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Поделиться колодой",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Друг может отсканировать QR-код камерой или открыть ссылку — колода сразу импортируется в «Синтара».",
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
                        text = if (shareResult != null) {
                            "Уровень ${deck.levelTag} • ${shareResult.includedCards} из ${shareResult.totalCards} слов в QR"
                        } else {
                            "Уровень ${deck.levelTag} • ${cards.size} слов"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .size(236.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR-код колоды ${deck.title}",
                        modifier = Modifier.size(208.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Не удалось сформировать QR-код для этой колоды. Используйте экспорт JSON-файла.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (shareResult?.isTruncatedForQr == true) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extended.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "В QR-код поместились первые ${shareResult.includedCards} из ${shareResult.totalCards} слов, чтобы код уверенно читался. Для всей колоды используйте JSON-экспорт.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onWarningContainer
                        )
                    }
                }
            }

            if (copiedNotice) {
                Text(
                    text = "Ссылка syntara:// скопирована в буфер обмена",
                    style = MaterialTheme.typography.labelMedium,
                    color = extended.success
                )
            }

            if (shareResult != null) {
                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Колода «${deck.title}» (${deck.levelTag}) для приложения Синтара:\n${shareResult.deepLink}"
                            )
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Отправить колоду"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Отправить ссылку другу")
                }

                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Syntara Deck Link", shareResult.deepLink))
                        copiedNotice = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Скопировать ссылку syntara://")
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
                        .defaultMinSize(minHeight = 48.dp),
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

@Composable
fun ImportPackPreviewDialog(
    pack: ParsedContentPack,
    sourceLabel: String = "QR / ссылка",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstDeck = pack.decks.firstOrNull()
    val totalCards = pack.decks.sumOf { it.cards.size }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт колоды") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Источник: $sourceLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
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
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Добавить в словарь")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
