package com.example.pathaudiotranscriber.auth.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pathaudiotranscriber.auth.AuthPage
import com.example.pathaudiotranscriber.auth.AuthRules
import com.example.pathaudiotranscriber.auth.AuthTask
import com.example.pathaudiotranscriber.auth.AuthUiState
import com.example.pathaudiotranscriber.auth.AuthUser
import com.example.pathaudiotranscriber.auth.AuthViewModel
import com.example.pathaudiotranscriber.auth.LocalAuthViewModel
import com.example.pathaudiotranscriber.auth.findActivity

private enum class AccountDialog { ChangePassword, SignOut, Delete, Privacy }

/** Ayarlar sekmesinin en üstündeki hesap bölümü. ViewModel'i AuthGate sağlar. */
@Composable
fun AccountSection(modifier: Modifier = Modifier) {
    val viewModel = LocalAuthViewModel.current ?: return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<AccountDialog?>(null) }
    val toast: (String) -> Unit = { Toast.makeText(context.applicationContext, it, Toast.LENGTH_LONG).show() }
    val open: (AccountDialog) -> Unit = { viewModel.clearSheet(); dialog = it }
    val close = { dialog = null; viewModel.clearSheet() }

    AccountCard(
        user = state.user,
        verifying = state.task == AuthTask.Verification,
        onSignIn = { viewModel.openAuth(AuthPage.Login) },
        onRegister = { viewModel.openAuth(AuthPage.Register) },
        onResend = { viewModel.resendVerification(toast) },
        onCheck = { viewModel.checkVerification(toast) },
        onChangePassword = { open(AccountDialog.ChangePassword) },
        onSignOut = { open(AccountDialog.SignOut) },
        onDelete = { open(AccountDialog.Delete) },
        onPrivacy = { open(AccountDialog.Privacy) },
        modifier = modifier
    )

    val user = state.user
    when (dialog) {
        AccountDialog.Privacy -> PrivacySheet(close)
        AccountDialog.SignOut -> AlertDialog(
            onDismissRequest = close,
            title = { Text("Çıkış yapılsın mı?") },
            text = { Text("Kayıtların, notların ve ayarların bu cihazda kalır. Uygulamayı hesapsız kullanmaya devam edebilirsin.") },
            confirmButton = { TextButton(onClick = { close(); viewModel.signOut { toast("Çıkış yapıldı.") } }) { Text("Çıkış yap") } },
            dismissButton = { TextButton(onClick = close) { Text("Vazgeç") } }
        )
        AccountDialog.ChangePassword -> if (user != null) ChangePasswordSheet(state, viewModel, close) { close(); toast("Şifren değiştirildi.") }
        // Silme bittiğinde kullanıcı null olur; tamamlanma bildirimi onDone üzerinden gelir.
        AccountDialog.Delete -> if (user != null) DeleteAccountSheet(user, state, viewModel, close) { message, localDeleted ->
            close(); toast(message)
            // Ana ekran geçmişi bellekte tutuyor: yeniden oluşturulmazsa silinen kayıtlar tekrar yazılabilir.
            if (localDeleted) context.findActivity()?.recreate()
        }
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountCard(
    user: AuthUser?,
    verifying: Boolean,
    onSignIn: () -> Unit, onRegister: () -> Unit,
    onResend: () -> Unit, onCheck: () -> Unit,
    onChangePassword: () -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit, onPrivacy: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp)) {
        if (user == null) {
            Column(Modifier.padding(24.dp)) {
                Text("Hesapsız kullanıyorsun", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Hesap açtığında bu cihazdaki kayıtların ve ayarların olduğu gibi kalır.",
                    Modifier.padding(top = 6.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onRegister, shape = ButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Hesap oluştur", fontWeight = FontWeight.Bold) }
                TextButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Hesabım var, giriş yap") }
            }
            return@Card
        }
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                Text(user.initials, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(user.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (user.email != null && user.email != user.label) {
                    Text(user.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tint = if (user.isEmailVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Icon(if (user.isEmailVerified) Icons.Default.Verified else Icons.Outlined.Info, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (user.isEmailVerified) "E-posta doğrulandı" else "E-posta doğrulanmadı", style = MaterialTheme.typography.labelMedium, color = tint)
                }
            }
        }
        if (!user.isEmailVerified) {
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCheck, enabled = !verifying) { Text("Doğruladım") }
                TextButton(onClick = onResend, enabled = !verifying) { Text("E-postayı yeniden gönder") }
                if (verifying) CircularProgressIndicator(Modifier.align(Alignment.CenterVertically).size(18.dp), strokeWidth = 2.dp)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp))
        if (user.hasPassword) AccountRow(Icons.Outlined.Lock, "Şifre değiştir", onChangePassword)
        AccountRow(Icons.Outlined.PrivacyTip, "Gizlilik bilgilendirmesi", onPrivacy)
        AccountRow(Icons.AutoMirrored.Filled.Logout, "Çıkış yap", onSignOut)
        HorizontalDivider(Modifier.padding(horizontal = 24.dp))
        AccountRow(Icons.Default.DeleteForever, "Hesabımı sil", onDelete, MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AccountRow(icon: ImageVector, text: String, onClick: () -> Unit, color: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(onClick = onClick, color = Color.Transparent, contentColor = color, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangePasswordSheet(state: AuthUiState, viewModel: AuthViewModel, onDismiss: () -> Unit, onDone: () -> Unit) {
    // Şifreler bilerek rememberSaveable ile saklanmaz: diske yazılabilecek duruma girmesinler.
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    val saving = state.task == AuthTask.ChangePassword
    val submit = { viewModel.changePassword(current, new, onDone) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetBody {
            SheetTitle("Şifre değiştir", "Güvenlik için önce mevcut şifreni doğrulayacağız.")
            ErrorCard(state.sheetError)
            PasswordField(current, { current = it }, "Mevcut şifre", enabled = !saving, imeAction = ImeAction.Next)
            Spacer(Modifier.height(8.dp))
            PasswordField(new, { new = it }, "Yeni şifre", enabled = !saving, onImeDone = submit)
            Spacer(Modifier.height(10.dp))
            PasswordScoreMeter(AuthRules.score(new))
            Spacer(Modifier.height(20.dp))
            PrimaryAuthButton("Şifreyi değiştir", "Değiştiriliyor...", loading = saving, enabled = !saving, onClick = submit)
        }
    }
}

/** Google Play'in istediği uygulama içi hesap silme: sonuçlar, kimlik doğrulama, son onay. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteAccountSheet(user: AuthUser, state: AuthUiState, viewModel: AuthViewModel, onDismiss: () -> Unit, onDone: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var alsoLocal by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    val verifying = state.task == AuthTask.Reauthenticate
    val deleting = state.task == AuthTask.Delete
    val busy by rememberUpdatedState(verifying || deleting)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !busy })
    val verified = { password = ""; step = 2 }

    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheetState) {
        SheetBody {
            Text("Adım ${step + 1} / 3", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            when (step) {
                0 -> {
                    SheetTitle("Hesabını sil", "${user.email ?: user.label} hesabı ve giriş bilgilerin kalıcı olarak silinir.")
                    Row(
                        Modifier.fillMaxWidth().toggleable(value = alsoLocal, role = Role.Checkbox, onValueChange = { alsoLocal = it }).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = alsoLocal, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Bu cihazdaki kayıtları da sil", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (alsoLocal) "Geçmiş, notlar, ses, video ve not görselleri silinir. Önce Ayarlar'dan yedek alabilirsin."
                                else "İşaretlemezsen geçmişin ve notların bu cihazda kalır.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryAuthButton("Devam et", "", loading = false, enabled = true, onClick = { step = 1 })
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Vazgeç") }
                }
                1 -> {
                    SheetTitle("Kimliğini doğrula", "Hesabı senden başkasının silemediğinden emin olmamız gerekiyor.")
                    ErrorCard(state.sheetError)
                    if (user.hasPassword) {
                        PasswordField(password, { password = it }, "Şifre", enabled = !verifying, onImeDone = { viewModel.reauthenticate(password, verified) })
                        Spacer(Modifier.height(16.dp))
                        PrimaryAuthButton("Doğrula", "Doğrulanıyor...", loading = verifying, enabled = !verifying, onClick = { viewModel.reauthenticate(password, verified) })
                    } else {
                        GoogleButton(loading = verifying, enabled = !verifying, text = "Google ile doğrula", onClick = {
                            context.findActivity()?.let { viewModel.reauthenticateWithGoogle(it, verified) }
                        })
                    }
                    TextButton(onClick = onDismiss, enabled = !verifying, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Vazgeç") }
                }
                else -> {
                    SheetTitle(
                        "Bu işlem geri alınamaz",
                        if (alsoLocal) "Hesabın ve bu cihazdaki tüm kayıtların, notların ve medya dosyaların silinecek."
                        else "Hesabın silinecek. Bu cihazdaki kayıtların kalacak."
                    )
                    ErrorCard(state.sheetError)
                    Button(
                        onClick = { if (!deleting) viewModel.deleteAccount(context, alsoLocal, onDone) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        shape = ButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) {
                        if (deleting) { CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onError, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)) }
                        Text(
                            when { deleting -> "Siliniyor..."; alsoLocal -> "Hesabı ve kayıtları sil"; else -> "Hesabı kalıcı olarak sil" },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onDismiss, enabled = !deleting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Vazgeç") }
                }
            }
        }
    }
}
