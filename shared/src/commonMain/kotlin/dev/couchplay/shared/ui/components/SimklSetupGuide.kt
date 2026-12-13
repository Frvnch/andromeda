package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay

private data class SimklGuideStep(
    val number: String,
    val title: String,
    val detail: String,
)

private val SIMKL_GUIDE_STEPS_EN = listOf(
    SimklGuideStep(
        number = "1",
        title = "Open Simkl Developer Settings",
        detail = "Scan the QR code or visit simkl.com/settings/developer (or on simkl.com click Profile icon → Settings → Developer) and sign in.",
    ),
    SimklGuideStep(
        number = "2",
        title = "Create a \"TV, devices & command line\" App",
        detail = "Click \"New App\", enter Andromeda as the name (version 1.0), and choose \"TV, devices & command line\" as the app type — do NOT pick Web/Browser or Server (no Redirect URI needed). Save.",
    ),
    SimklGuideStep(
        number = "3",
        title = "Open Your App & Copy the Client ID",
        detail = "Click your new Andromeda app on the Developer page and copy the Client ID (the 64-character public key — not a Client Secret).",
    ),
    SimklGuideStep(
        number = "4",
        title = "Paste Your Client ID & Generate PIN",
        detail = "Paste your Client ID into the Simkl Client ID field, click Generate PIN, then scan the PIN QR code or visit simkl.com/pin to approve.",
    ),
)

private val SIMKL_GUIDE_STEPS_FR = listOf(
    SimklGuideStep(
        number = "1",
        title = "Ouvrez les paramètres développeur Simkl",
        detail = "Scannez le code QR ou ouvrez simkl.com/settings/developer (ou sur simkl.com : icône Profil → Settings → Developer) et connectez-vous.",
    ),
    SimklGuideStep(
        number = "2",
        title = "Créez une app « TV, devices & command line »",
        detail = "Cliquez sur « New App », entrez Andromeda comme nom (version 1.0), et choisissez « TV, devices & command line » comme type d'app — ne choisissez PAS Web/Navigateur ni Serveur (aucun Redirect URI requis). Enregistrez.",
    ),
    SimklGuideStep(
        number = "3",
        title = "Ouvrez votre app et copiez le Client ID",
        detail = "Cliquez sur votre nouvelle app Andromeda sur la page Developer et copiez le Client ID (la clé publique de 64 caractères — pas le Client Secret).",
    ),
    SimklGuideStep(
        number = "4",
        title = "Collez votre Client ID et générez un PIN",
        detail = "Collez votre Client ID dans le champ Simkl Client ID, cliquez sur Générer un PIN, puis scannez le code QR ou ouvrez simkl.com/pin pour approuver.",
    ),
)

@Composable
fun SimklSetupGuideCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onNotifyStatus: (String) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val isFrench = strings.isFrench
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
    val steps = if (isFrench) SIMKL_GUIDE_STEPS_FR else SIMKL_GUIDE_STEPS_EN

    Column(
        modifier = modifier
            .fillMaxWidth()
            .groupedSurface(RoundedCornerShape(14.dp), Color(0x990A0C12))
            .padding(if (compact) 14.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isFrench) "COMMENT OBTENIR VOTRE CLIENT ID SIMKL" else "HOW TO GET YOUR SIMKL CLIENT ID",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                color = CouchColors.AccentStarlight,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x248AB4F8))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (isFrench) "Type : TV, devices & command line" else "App Type: TV, devices & command line",
                    color = CouchColors.AccentStarlight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 11.dp),
            ) {
                steps.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(0x268AB4F8)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = step.number,
                                color = CouchColors.AccentStarlight,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = if (compact) 13.sp else 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                            )
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (compact) 12.sp else 12.5.sp,
                                    lineHeight = if (compact) 17.sp else 18.sp,
                                ),
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }
                }

                FocusableSurface(
                    onClick = {
                        runCatching { uriHandler.openUri(SimklClient.DEVELOPER_SETTINGS_URL) }
                        clipboardManager.setText(AnnotatedString(SimklClient.DEVELOPER_SETTINGS_URL))
                        onNotifyStatus(
                            if (isFrench) "Lien copié : simkl.com/settings/developer"
                            else "Copied: simkl.com/settings/developer",
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    containerColor = Color(0x1C8AB4F8),
                    focusedContainerColor = Color.White,
                    border = BorderStroke(1.dp, Color(0x388AB4F8)),
                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                ) { focused ->
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isFrench) "Ouvrir simkl.com/settings/developer" else "Open simkl.com/settings/developer",
                            color = if (focused) CouchColors.BgVoid else CouchColors.AccentStarlight,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = if (focused) CouchColors.BgVoid else CouchColors.AccentStarlight,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.width(if (compact) 122.dp else 136.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QrCodeBox(
                    content = SimklClient.DEVELOPER_SETTINGS_URL,
                    size = if (compact) 114.dp else 128.dp,
                    cornerRadius = 12.dp,
                )
                Text(
                    text = if (isFrench) "Scannez pour ouvrir" else "Scan on your phone",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "simkl.com/settings/developer",
                    color = CouchColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    lineHeight = 13.sp,
                )
            }
        }
    }
}

/**
 * Shared Simkl PIN Authorization card rendered in both Settings and Onboarding.
 * Displays:
 * - Instant loading state while generating a PIN code
 * - High-contrast scannable QR code targeting `simkl.com/pin?user_code=...` (auto-fills PIN on phone)
 * - Full un-truncated PIN code (`XXXX-XXXX`), Copy PIN button, clickable authorize link, countdown, and New Code / Cancel actions
 * - Clear error feedback card when Simkl rejects a Client ID or app type
 */
@Composable
fun SimklPinAuthorizationCard(
    simklAuthUi: SimklAuthUiState,
    accentColor: Color = CouchColors.AccentStarlight,
    onRegenerate: () -> Unit,
    onCancel: () -> Unit,
    onNotifyStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isFrench = strings.isFrench
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current

    if (!simklAuthUi.polling && !simklAuthUi.requesting && simklAuthUi.statusMessage.isBlank()) {
        return
    }

    when {
        simklAuthUi.requesting && simklAuthUi.userCode.isBlank() -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF181922))
                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (isFrench) "Génération du code PIN Simkl..." else "Generating Simkl PIN code...",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                    )
                }
                TvActionButton(
                    label = strings.cancelBtn,
                    compact = true,
                    onClick = onCancel,
                )
            }
        }

        simklAuthUi.userCode.isNotBlank() && simklAuthUi.polling -> {
            var remainingSec by remember(simklAuthUi.expiresAtMs) {
                mutableLongStateOf(((simklAuthUi.expiresAtMs - currentTimeMillis()) / 1000L).coerceAtLeast(0L))
            }
            LaunchedEffect(simklAuthUi.expiresAtMs) {
                while (simklAuthUi.expiresAtMs > 0L) {
                    val left = ((simklAuthUi.expiresAtMs - currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    remainingSec = left
                    if (left <= 0L) break
                    delay(1000L)
                }
            }
            val countdownLabel = remember(remainingSec) {
                if (remainingSec <= 0L) "" else {
                    val m = remainingSec / 60L
                    val s = remainingSec % 60L
                    "${m}:${s.toString().padStart(2, '0')}"
                }
            }
            val qrUrl = simklAuthUi.qrTargetUrl
            val displayCode = simklAuthUi.userCode.trim().uppercase()

            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF181922))
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left column: High-contrast scannable QR code opening simkl.com/pin with PIN pre-filled
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.width(164.dp),
                    ) {
                        QrCodeBox(
                            content = qrUrl,
                            size = 152.dp,
                            cornerRadius = 14.dp,
                        )
                        Text(
                            text = if (isFrench) "Scannez avec votre téléphone" else "Scan with your phone",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (isFrench) "simkl.com/pin (code pré-rempli)" else "simkl.com/pin (auto-fills PIN)",
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // Right column: Clickable authorize link + full PIN display + Copy button
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isFrench) {
                                    "1. Scannez le code QR ou ouvrez simkl.com/pin"
                                } else {
                                    "1. Scan the QR code or open simkl.com/pin"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            FocusableSurface(
                                onClick = {
                                    runCatching { uriHandler.openUri(qrUrl) }
                                    clipboardManager.setText(AnnotatedString(qrUrl))
                                    onNotifyStatus(
                                        if (isFrench) "Lien Simkl copié" else "Simkl link copied",
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                containerColor = Color(0x18FFFFFF),
                                focusedContainerColor = Color.White,
                                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                focusedBorder = BorderStroke(1.5.dp, Color.White),
                            ) { focused ->
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "${strings.simklAuthorizeLink} · simkl.com/pin",
                                        color = if (focused) CouchColors.BgVoid else accentColor,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = if (focused) CouchColors.BgVoid else accentColor,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.simklStep2,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF282A36))
                                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 20.dp, vertical = 11.dp),
                                ) {
                                    Text(
                                        text = displayCode,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 3.sp,
                                        softWrap = false,
                                        color = Color.White,
                                    )
                                }
                                FocusableSurface(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(displayCode))
                                        onNotifyStatus(
                                            if (isFrench) "Code PIN Simkl copié" else "Simkl PIN copied",
                                        )
                                    },
                                    modifier = Modifier.size(46.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = Color(0xFF282A36),
                                    focusedContainerColor = Color.White,
                                    border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                                    contentAlignment = Alignment.Center,
                                ) { focused ->
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = if (isFrench) "Copier le PIN" else "Copy PIN",
                                        tint = if (focused) CouchColors.BgVoid else Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0x16FFFFFF))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (countdownLabel.isNotEmpty()) {
                                "${strings.simklWaiting} ($countdownLabel)"
                            } else {
                                strings.simklWaiting
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton(
                            label = if (isFrench) "Nouveau code" else "New Code",
                            leadingIcon = Icons.Rounded.Refresh,
                            compact = true,
                            onClick = onRegenerate,
                        )
                        TvActionButton(
                            label = strings.cancelBtn,
                            compact = true,
                            onClick = onCancel,
                        )
                    }
                }
            }
        }

        simklAuthUi.statusMessage.isNotBlank() -> {
            val isErr = simklAuthUi.isError
            val bg = if (isErr) Color(0x1FFF453A) else Color(0x1F30D158)
            val borderCol = if (isErr) Color(0x55FF453A) else Color(0x4430D158)
            val fg = if (isErr) Color(0xFFFF9A94) else CouchColors.WatchedEmerald
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = simklAuthUi.statusMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = fg,
                    modifier = Modifier.weight(1f),
                )
                if (isErr) {
                    TvActionButton(
                        label = if (isFrench) "Réessayer" else "Retry",
                        compact = true,
                        onClick = onRegenerate,
                    )
                }
            }
        }
    }
}
