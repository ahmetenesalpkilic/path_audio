package com.example.pathaudiotranscriber.auth.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pathaudiotranscriber.auth.PasswordScore
import com.example.pathaudiotranscriber.auth.SignalPhase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

internal val FieldShape = RoundedCornerShape(16.dp)
internal val ButtonShape = RoundedCornerShape(20.dp)

/** Sistem ayarlarında animasyonlar kapalıysa true. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

private const val BARS = 23

/** Sabit, konuşma benzeri zarf: her açılışta aynı imza görünür. */
private val envelope = FloatArray(BARS) { i ->
    val x = i / (BARS - 1f)
    val hump = sin(PI * x).toFloat()
    (0.18f + 0.82f * hump * abs(sin(x * 13.7f + 0.6f) * 0.65f + sin(x * 5.1f) * 0.35f)).coerceIn(0.14f, 1f)
}

/**
 * İmza öğesi. Boşta yavaşça nefes alır, yüklenirken soldan sağa akar, hatada düzleşir,
 * başarıda tam yüksekliğe açılır. Süs değildir: işlemin durumunu anlatır.
 */
@Composable
internal fun SignalWave(phase: SignalPhase, modifier: Modifier = Modifier, height: Dp = 56.dp) {
    val reduced = rememberReducedMotion()
    val gain by animateFloatAsState(
        when (phase) { SignalPhase.Idle -> 0.72f; SignalPhase.Loading -> 0.85f; SignalPhase.Error -> 0.1f; SignalPhase.Success -> 1f },
        tween(if (reduced) 0 else 380), label = "genlik"
    )
    val color by animateColorAsState(
        if (phase == SignalPhase.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        tween(260), label = "renk"
    )
    // Tek döngü değeri; yalnızca çizim aşamasında okunur, yeniden oluşturma (recomposition) yapmaz.
    val clock = if (reduced) null else rememberInfiniteTransition(label = "dalga").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (phase == SignalPhase.Loading) 1100 else 4200, easing = LinearEasing), RepeatMode.Restart), label = "saat"
    )
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }) {
        val t = clock?.value ?: 0.25f
        val gap = 5.dp.toPx()
        val bar = 4.dp.toPx()
        val total = BARS * bar + (BARS - 1) * gap
        val scale = (size.width / total).coerceAtMost(1f)
        val step = (bar + gap) * scale
        val start = (size.width - total * scale) / 2
        for (i in 0 until BARS) {
            val x = i / (BARS - 1f)
            val breathe = if (phase == SignalPhase.Idle) 0.9f + 0.1f * sin(2 * PI * (t + x * 0.6)).toFloat() else 1f
            val sweep = if (phase == SignalPhase.Loading) (1f - abs(t * 1.4f - 0.2f - x) * 4f).coerceIn(0f, 1f) else 0f
            val h = (size.height * (envelope[i] * gain * breathe + sweep * 0.2f)).coerceIn(bar * scale, size.height)
            val alpha = if (phase == SignalPhase.Loading && !reduced) 0.35f + 0.65f * sweep else 0.55f + 0.45f * envelope[i]
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(start + i * step, (size.height - h) / 2),
                size = Size(bar * scale, h),
                cornerRadius = CornerRadius(bar * scale / 2)
            )
        }
    }
}

@Composable
internal fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    onImeDone: () -> Unit = {},
    onBlur: () -> Unit = {},
    supporting: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    var hadFocus by remember { mutableStateOf(false) }
    val message = error ?: supporting
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(leadingIcon, contentDescription = null) },
        trailingIcon = trailing,
        isError = error != null,
        supportingText = if (message == null) null else { { Text(message) } },
        enabled = enabled,
        singleLine = true,
        shape = FieldShape,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            autoCorrectEnabled = false,
            keyboardType = keyboardType,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onDone = { onImeDone() }),
        modifier = modifier.fillMaxWidth().onFocusChanged {
            if (hadFocus && !it.isFocused) onBlur()
            hadFocus = it.isFocused
        }
    )
}

@Composable
internal fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onImeDone: () -> Unit = {},
    onBlur: () -> Unit = {}
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    AuthTextField(
        value = value, onValueChange = onValueChange, label = label, leadingIcon = Icons.Outlined.Lock,
        modifier = modifier, error = error, enabled = enabled, keyboardType = KeyboardType.Password,
        imeAction = imeAction, onImeDone = onImeDone, onBlur = onBlur,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailing = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Şifreyi gizle" else "Şifreyi göster"
                )
            }
        }
    )
}

/** Yükleme sırasında boyutu ve yeri değişmeyen ana düğme. */
@Composable
internal fun PrimaryAuthButton(text: String, loadingText: String, loading: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = { if (!loading) onClick() },
        enabled = enabled || loading,
        shape = ButtonShape,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(if (loading) loadingText else text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun GoogleButton(loading: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, text: String = "Google ile devam et") {
    OutlinedButton(
        onClick = { if (!loading) onClick() },
        enabled = enabled || loading,
        shape = ButtonShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text("G", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(12.dp))
        Text(
            if (loading) "Google açılıyor..." else text,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center
        )
    }
}

/** Hata, alanların üstünde açılır ve ekran okuyucuya kendiliğinden duyurulur. */
@Composable
internal fun ErrorCard(message: String?, modifier: Modifier = Modifier) {
    // Kapanış animasyonu sırasında metin boşalmasın diye son mesaj tutulur.
    var last by remember { mutableStateOf("") }
    if (message != null) last = message
    AnimatedVisibility(visible = message != null, modifier = modifier) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = FieldShape,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(last, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Şifre gücü, boyanma skoru gibi okunur: 1+ zayıf, 2+ orta, 3+ güçlü. */
@Composable
internal fun PasswordScoreMeter(score: PasswordScore, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val description = if (score == PasswordScore.Empty) "Şifre gücü henüz ölçülmedi. ${score.label}" else "Şifre gücü: ${score.label}, 3 üzerinden ${score.level}"
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i ->
                val color by animateColorAsState(
                    when {
                        i >= score.level -> scheme.outlineVariant
                        score == PasswordScore.Weak -> scheme.error
                        else -> scheme.primary.copy(alpha = if (score == PasswordScore.Medium) 0.65f else 1f)
                    }, tween(220), label = "skor$i"
                )
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (score == PasswordScore.Empty) score.label else "${score.code}  ${score.label}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (score == PasswordScore.Weak) scheme.error else scheme.onSurfaceVariant
        )
    }
}
