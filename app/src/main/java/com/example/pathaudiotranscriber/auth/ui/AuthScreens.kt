package com.example.pathaudiotranscriber.auth.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pathaudiotranscriber.auth.AuthPage
import com.example.pathaudiotranscriber.auth.AuthRules
import com.example.pathaudiotranscriber.auth.AuthTask
import com.example.pathaudiotranscriber.auth.AuthUiState
import com.example.pathaudiotranscriber.auth.AuthViewModel
import com.example.pathaudiotranscriber.auth.findActivity

/** Ekranların ihtiyaç duyduğu eylemler; önizlemede boş bırakılabilir. */
internal class AuthActions(
    val onName: (String) -> Unit = {},
    val onEmail: (String) -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onEmailBlur: () -> Unit = {},
    val onPasswordBlur: () -> Unit = {},
    val onPrivacy: (Boolean) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onGoogle: () -> Unit = {},
    val onForgot: () -> Unit = {},
    val onPrivacyInfo: () -> Unit = {},
    val onPage: (AuthPage) -> Unit = {},
    val onGuest: () -> Unit = {},
    val onClose: () -> Unit = {}
)

@Composable
internal fun AuthFlow(state: AuthUiState, viewModel: AuthViewModel) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var showReset by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }

    val actions = remember(viewModel, context) {
        AuthActions(
            onName = viewModel::setName,
            onEmail = viewModel::setEmail,
            onPassword = viewModel::setPassword,
            onEmailBlur = viewModel::onEmailBlur,
            onPasswordBlur = viewModel::onPasswordBlur,
            onPrivacy = viewModel::setPrivacyAccepted,
            onSubmit = { focus.clearFocus(); viewModel.submit() },
            onGoogle = { focus.clearFocus(); context.findActivity()?.let(viewModel::signInWithGoogle) },
            onForgot = { focus.clearFocus(); viewModel.clearSheet(); showReset = true },
            onPrivacyInfo = { focus.clearFocus(); showPrivacy = true },
            onPage = { focus.clearFocus(); viewModel.showPage(it) },
            onGuest = { focus.clearFocus(); viewModel.continueAsGuest() },
            onClose = { focus.clearFocus(); viewModel.closeAuth() }
        )
    }
    AuthScreen(state, actions)

    if (showReset) ForgotPasswordSheet(state, viewModel) { showReset = false; viewModel.clearSheet() }
    if (showPrivacy) PrivacySheet { showPrivacy = false }
}

/** Durumsuz ekran: tek sütun (telefon) veya marka solda, kart sağda (yatay ve tablet). */
@Composable
internal fun AuthScreen(state: AuthUiState, actions: AuthActions) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Ölçü klavye boşluğundan önce alınır: klavye açılınca düzen değişip odak kaybolmaz.
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            val wide = maxWidth >= 840.dp || (maxWidth >= 600.dp && maxWidth > maxHeight)
            val viewport = maxHeight
            Box(Modifier.fillMaxSize().imePadding()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (wide) {
                        Row(
                            Modifier.widthIn(max = 1040.dp).fillMaxWidth().heightIn(min = viewport).padding(horizontal = 32.dp, vertical = 24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Brand(state, Modifier.weight(1f))
                            Spacer(Modifier.width(40.dp))
                            Column(Modifier.weight(1f).widthIn(max = 480.dp)) { SlideCard(state, actions); Footer(state, actions) }
                        }
                    } else {
                        Column(
                            Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = viewport).padding(horizontal = 20.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Brand(state, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(24.dp))
                            SlideCard(state, actions)
                            Footer(state, actions)
                        }
                    }
                }
            }
            if (state.entered) {
                IconButton(onClick = actions.onClose, enabled = !state.busy, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Giriş ekranını kapat")
                }
            }
        }
    }
}

@Composable
private fun Brand(state: AuthUiState, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SignalWave(state.phase)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("PathAudio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Patoloji ses kayıtların, yazıya dökülmüş halde.",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Lam: üstte buzlu etiket şeridi, altında cam yüzey. */
@Composable
private fun SlideCard(state: AuthUiState, actions: AuthActions) {
    val register = state.page == AuthPage.Register
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text(
                    if (register) "Hesap oluştur" else "Giriş yap",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp)) {
                ErrorCard(state.error)
                GoogleButton(loading = state.task == AuthTask.Google, enabled = !state.busy, onClick = actions.onGoogle)
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text("veya e-posta ile", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.weight(1f))
                }
                AnimatedContent(
                    targetState = register,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    label = "form"
                ) { isRegister -> if (isRegister) RegisterForm(state, actions) else LoginForm(state, actions) }
            }
        }
    }
}

@Composable
private fun LoginForm(state: AuthUiState, actions: AuthActions) {
    Column {
        EmailField(state, actions)
        Spacer(Modifier.height(8.dp))
        PasswordField(
            state.password, actions.onPassword, "Şifre", error = state.passwordError, enabled = !state.busy,
            onImeDone = actions.onSubmit
        )
        TextButton(onClick = actions.onForgot, enabled = !state.busy, modifier = Modifier.align(Alignment.End)) { Text("Şifremi unuttum") }
        Spacer(Modifier.height(4.dp))
        PrimaryAuthButton("Giriş yap", "Giriş yapılıyor...", loading = state.task == AuthTask.Email, enabled = !state.busy, onClick = actions.onSubmit)
    }
}

@Composable
private fun RegisterForm(state: AuthUiState, actions: AuthActions) {
    Column {
        AuthTextField(
            state.name, actions.onName, "Ad soyad (isteğe bağlı)", Icons.Outlined.Person, enabled = !state.busy,
            capitalization = KeyboardCapitalization.Words
        )
        Spacer(Modifier.height(8.dp))
        EmailField(state, actions)
        Spacer(Modifier.height(8.dp))
        PasswordField(
            state.password, actions.onPassword, "Şifre", error = state.passwordError, enabled = !state.busy,
            onBlur = actions.onPasswordBlur, onImeDone = actions.onSubmit
        )
        Spacer(Modifier.height(10.dp))
        PasswordScoreMeter(AuthRules.score(state.password))
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = state.privacyAccepted, enabled = !state.busy, role = Role.Checkbox, onValueChange = actions.onPrivacy
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = state.privacyAccepted, onCheckedChange = null, enabled = !state.busy, modifier = Modifier.padding(12.dp))
            Text("Gizlilik bilgilendirmesini okudum.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        if (state.privacyError) {
            Text("Devam etmek için bu kutuyu işaretle", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = actions.onPrivacyInfo) { Text("Bilgilendirmeyi oku") }
        Spacer(Modifier.height(4.dp))
        PrimaryAuthButton("Hesap oluştur", "Hesap oluşturuluyor...", loading = state.task == AuthTask.Email, enabled = !state.busy, onClick = actions.onSubmit)
    }
}

@Composable
private fun EmailField(state: AuthUiState, actions: AuthActions) = AuthTextField(
    state.email, actions.onEmail, "E-posta", Icons.Outlined.Email, error = state.emailError, enabled = !state.busy,
    keyboardType = KeyboardType.Email, onBlur = actions.onEmailBlur
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Footer(state: AuthUiState, actions: AuthActions) {
    val register = state.page == AuthPage.Register
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // FlowRow: büyük arayüz ölçeğinde metin ve düğme alt alta geçer, taşmaz.
        FlowRow(horizontalArrangement = Arrangement.Center, verticalArrangement = Arrangement.Center) {
            Text(
                if (register) "Zaten hesabın var mı?" else "Hesabın yok mu?",
                Modifier.align(Alignment.CenterVertically),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { actions.onPage(if (register) AuthPage.Login else AuthPage.Register) }, enabled = !state.busy) {
                Text(if (register) "Giriş yap" else "Hesap oluştur", fontWeight = FontWeight.Bold)
            }
        }
        if (!state.entered) {
            TextButton(onClick = actions.onGuest, enabled = !state.busy) { Text("Hesapsız devam et") }
            Text(
                "Kayıtların bu cihazda tutulur. Hesabı sonra Ayarlar'dan açabilirsin.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForgotPasswordSheet(state: AuthUiState, viewModel: AuthViewModel, onDismiss: () -> Unit) {
    var email by rememberSaveable { mutableStateOf(state.email) }
    val sending = state.task == AuthTask.Reset
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetBody {
            val sentTo = state.resetSentTo
            if (sentTo == null) {
                SheetTitle("Şifreni sıfırla", "E-posta adresini yaz, yeni şifre belirleyeceğin bağlantıyı gönderelim.")
                AuthTextField(
                    email, { email = it.trim() }, "E-posta", Icons.Outlined.Email, error = state.sheetError, enabled = !sending,
                    keyboardType = KeyboardType.Email, imeAction = ImeAction.Done, onImeDone = { viewModel.sendReset(email) }
                )
                Spacer(Modifier.height(16.dp))
                PrimaryAuthButton("Bağlantı gönder", "Gönderiliyor...", loading = sending, enabled = !sending, onClick = { viewModel.sendReset(email) })
            } else {
                Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                // Adresin kayıtlı olup olmadığı bilerek söylenmez.
                SheetTitle("Gelen kutunu kontrol et", "$sentTo adresiyle bir hesap varsa sıfırlama bağlantısı gönderildi. Görmüyorsan spam klasörüne bak.")
                PrimaryAuthButton("Girişe dön", "", loading = false, enabled = true, onClick = onDismiss)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacySheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetBody {
            SheetTitle("Gizlilik bilgilendirmesi", "Hesabın ve kayıtların nerede tutulduğunun özeti.")
            PRIVACY_POINTS.forEach { (title, body) ->
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(body, Modifier.padding(top = 2.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrimaryAuthButton("Kapat", "", loading = false, enabled = true, onClick = onDismiss)
        }
    }
}

private val PRIVACY_POINTS = listOf(
    "Hesap bilgilerin" to "E-posta adresin, varsa adın ve hesap kimliğin Google'ın Firebase Authentication hizmetinde saklanır. Şifreni PathAudio göremez.",
    "Kayıtların ve notların" to "Bu cihazda tutulur, PathAudio hesabına yüklenmez. Android yedeklemesi açıksa cihaz yedeğine dahil olabilir.",
    "Deşifre ve yapay zeka" to "Deşifre başlattığında ses Deepgram'a, özet, çeviri veya kontrol istediğinde içerik Google Gemini'ye gönderilir.",
    "Reklamlar" to "Uygulama Google AdMob reklamları gösterir. Reklam onayın hesabından ayrı yönetilir.",
    "Hesabını silmek" to "Ayarlar > Hesap > Hesabımı sil adımından hesabını kalıcı olarak silebilirsin."
)

@Composable
internal fun SheetBody(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 24.dp, end = 24.dp, bottom = 32.dp), content = content)
}

@Composable
internal fun SheetTitle(title: String, body: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(body, Modifier.padding(top = 6.dp, bottom = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
