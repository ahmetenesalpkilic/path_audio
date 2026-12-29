package com.example.pathaudiotranscriber.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pathaudiotranscriber.auth.ui.AuthFlow
import com.example.pathaudiotranscriber.ui.theme.PathAudioTranscriberTheme

/** Ayarlar içindeki hesap bölümünün, ara katmanlardan parametre geçirmeden ViewModel'e ulaşması için. */
val LocalAuthViewModel = staticCompositionLocalOf<AuthViewModel?> { null }

/**
 * Giriş ekranı ile ana uygulama arasındaki kapı.
 *
 * - Oturum cihazdan eşzamanlı okunduğu için doğru ekran ilk karede çizilir.
 * - Giriş sonradan Ayarlar'dan açılırsa ana uygulama arkada yaşamaya devam eder; süren deşifre kesilmez.
 * - [onEntered] reklam onayını, [content] ise mikrofon iznini başlatır; ikisi de karşılamadan sonra gelir.
 */
@Composable
fun AuthGate(viewModel: AuthViewModel, onEntered: () -> Unit, content: @Composable () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalAuthViewModel provides viewModel) {
        Box(Modifier.fillMaxSize()) {
            if (state.entered) {
                LaunchedEffect(Unit) { onEntered() }
                val blur by animateDpAsState(
                    targetValue = if (state.authVisible) 14.dp else 0.dp,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "odak"
                )
                // Mikroskopta netleme: içerik bulanıktan nete gelir (blur Android 12+ ister, altında yalnızca solma olur).
                val focusing = blur > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                Box(if (focusing) Modifier.fillMaxSize().blur(blur) else Modifier.fillMaxSize()) { content() }
            }
            AnimatedVisibility(
                visible = state.authVisible,
                enter = fadeIn(tween(220)) + slideInVertically(tween(320)) { it / 12 },
                exit = fadeOut(tween(360)) + scaleOut(tween(360), targetScale = 1.04f)
            ) {
                AuthTheme {
                    BackHandler(enabled = state.page == AuthPage.Register || state.entered) {
                        if (state.page == AuthPage.Register) viewModel.showPage(AuthPage.Login) else viewModel.closeAuth()
                    }
                    AuthFlow(state, viewModel)
                }
            }
        }
    }
}

/** Kullanıcının Ayarlar'da seçtiği patoloji temasını giriş ekranına da uygular. */
@Composable
private fun AuthTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val selection = remember {
        context.getSharedPreferences("PathAudioPrefs", Context.MODE_PRIVATE).getInt("theme_selection", 0)
    }
    PathAudioTranscriberTheme(themeSelection = selection, content = content)
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
