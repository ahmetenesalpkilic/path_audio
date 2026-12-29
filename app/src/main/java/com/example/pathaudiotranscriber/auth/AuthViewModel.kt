package com.example.pathaudiotranscriber.auth

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Form, oturum ve hesap durumunu tutar. Döndürme ve arayüz boyutu değişiminde (recreate) korunur.
 * Şifreler yalnızca bellekte durur, SavedState'e veya diske yazılmaz.
 */
class AuthViewModel(
    private val repository: AuthRepository,
    private val prefs: SharedPreferences
) : ViewModel() {

    private val _state: MutableStateFlow<AuthUiState>
    val state: StateFlow<AuthUiState>

    init {
        val user = repository.user.value
        val entered = user != null || prefs.getBoolean(KEY_GUEST, false)
        _state = MutableStateFlow(AuthUiState(user = user, entered = entered, authVisible = !entered))
        state = _state.asStateFlow()
        viewModelScope.launch { repository.user.collect { u -> _state.update { it.copy(user = u) } } }
    }

    // --- Form ---

    fun setName(value: String) = _state.update { it.copy(name = value.take(60)) }

    fun setEmail(value: String) = _state.update {
        val clean = value.trim()
        // Hata görünür olduktan sonra her tuşta yeniden değerlendirilir; yazarken erken uyarı verilmez.
        it.copy(email = clean, emailError = if (it.emailError != null) AuthRules.emailError(clean) else null, error = null)
    }

    fun setPassword(value: String) = _state.update {
        it.copy(password = value, passwordError = if (it.passwordError != null) passwordError(it.page, value) else null, error = null)
    }

    fun setPrivacyAccepted(value: Boolean) = _state.update { it.copy(privacyAccepted = value, privacyError = false) }

    fun onEmailBlur() = _state.update {
        if (it.email.isEmpty()) it else it.copy(emailError = AuthRules.emailError(it.email))
    }

    fun onPasswordBlur() = _state.update {
        if (it.password.isEmpty()) it else it.copy(passwordError = passwordError(it.page, it.password))
    }

    fun showPage(page: AuthPage) = _state.update {
        if (it.busy) it else it.copy(page = page, password = "", emailError = null, passwordError = null, privacyError = false, error = null)
    }

    private fun passwordError(page: AuthPage, value: String): String? =
        if (page == AuthPage.Register) AuthRules.newPasswordError(value)
        else if (value.isEmpty()) "Şifreni yaz" else null

    // --- Giriş akışı ---

    fun openAuth(page: AuthPage) = _state.update {
        it.copy(authVisible = true, page = page, password = "", privacyAccepted = false, emailError = null, passwordError = null, privacyError = false, error = null, succeeded = false)
    }

    fun closeAuth() = _state.update { if (it.busy || !it.entered) it else it.copy(authVisible = false, password = "") }

    fun continueAsGuest() {
        if (_state.value.busy) return
        prefs.edit().putBoolean(KEY_GUEST, true).apply()
        _state.update { it.copy(entered = true, authVisible = false, password = "", error = null) }
    }

    fun submit() {
        val s = _state.value
        val emailError = AuthRules.emailError(s.email)
        val passwordError = passwordError(s.page, s.password)
        val privacyMissing = s.page == AuthPage.Register && !s.privacyAccepted
        if (emailError != null || passwordError != null || privacyMissing) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError, privacyError = privacyMissing) }
            return
        }
        run(AuthTask.Email, onError = { m -> _state.update { it.copy(error = m) } }) {
            if (s.page == AuthPage.Register) repository.register(s.name.trim(), s.email, s.password)
            else repository.signIn(s.email, s.password)
            finishSignIn()
        }
    }

    fun signInWithGoogle(activity: Activity) =
        run(AuthTask.Google, onError = { m -> _state.update { it.copy(error = m) } }) {
            repository.signInWithGoogle(activity)
            finishSignIn()
        }

    private suspend fun finishSignIn() {
        // Çıkış yapan kullanıcı uygulamada misafir olarak kalır, karşılama ekranına geri düşmez.
        prefs.edit().putBoolean(KEY_GUEST, true).apply()
        _state.update { it.copy(succeeded = true) }
        delay(520) // dalga formunun "odaklandı" anı
        _state.update { it.copy(succeeded = false, entered = true, authVisible = false, name = "", password = "", privacyAccepted = false) }
    }

    // --- Şifre sıfırlama ---

    fun clearSheet() = _state.update { it.copy(resetSentTo = null, sheetError = null) }

    fun sendReset(email: String) {
        AuthRules.emailError(email)?.let { m -> _state.update { it.copy(sheetError = m) }; return }
        run(AuthTask.Reset, onError = ::sheetError) {
            repository.sendPasswordReset(email.trim())
            _state.update { it.copy(resetSentTo = email.trim()) }
        }
    }

    // --- Hesap yönetimi ---

    fun resendVerification(onResult: (String) -> Unit) = run(AuthTask.Verification, onError = onResult) {
        repository.sendVerificationEmail()
        onResult("Doğrulama e-postası gönderildi. Gelen kutunu ve spam klasörünü kontrol et.")
    }

    fun checkVerification(onResult: (String) -> Unit) = run(AuthTask.Verification, onError = onResult) {
        repository.refresh()
        onResult(
            if (repository.user.value?.isEmailVerified == true) "E-posta adresin doğrulandı."
            else "Henüz doğrulanmamış. E-postadaki bağlantıya dokunup yeniden dene."
        )
    }

    fun changePassword(current: String, new: String, onDone: () -> Unit) {
        val problem = when {
            current.isEmpty() -> "Mevcut şifreni yaz"
            AuthRules.newPasswordError(new) != null -> AuthRules.newPasswordError(new)
            current == new -> "Yeni şifre eskisinden farklı olmalı"
            else -> null
        }
        if (problem != null) { sheetError(problem); return }
        run(AuthTask.ChangePassword, onError = ::sheetError) {
            repository.reauthenticate(current)
            repository.updatePassword(new)
            onDone()
        }
    }

    fun reauthenticate(password: String, onDone: () -> Unit) {
        if (password.isEmpty()) { sheetError("Şifreni yaz"); return }
        run(AuthTask.Reauthenticate, onError = ::sheetError) { repository.reauthenticate(password); onDone() }
    }

    fun reauthenticateWithGoogle(activity: Activity, onDone: () -> Unit) =
        run(AuthTask.Reauthenticate, onError = ::sheetError) { repository.reauthenticateWithGoogle(activity); onDone() }

    /** Önce hesap silinir. Hesap silinemezse yerel kayıtlara dokunulmaz. */
    fun deleteAccount(context: Context, alsoLocalRecords: Boolean, onDone: (message: String, localDeleted: Boolean) -> Unit) {
        val app = context.applicationContext
        run(AuthTask.Delete, onError = ::sheetError) {
            repository.deleteAccount()
            if (!alsoLocalRecords) {
                onDone("Hesabın silindi. Bu cihazdaki kayıtların duruyor.", false)
            } else {
                val cleaned = try { LocalDataCleaner.deleteRecords(app); true }
                catch (e: CancellationException) { throw e } catch (e: Exception) { false }
                onDone(
                    if (cleaned) "Hesabın ve bu cihazdaki kayıtların silindi."
                    else "Hesabın silindi, ancak bazı yerel kayıtlar silinemedi. Geçmiş ve Notlar'dan kontrol et.",
                    true
                )
            }
        }
    }

    fun signOut(onDone: () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch { repository.signOut(); onDone() }
    }

    private fun sheetError(message: String) = _state.update { it.copy(sheetError = message) }

    private fun run(task: AuthTask, onError: (String) -> Unit, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(task = task, error = null, sheetError = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: AuthCancelledException) {
                // Kullanıcı vazgeçti: sessizce forma dönülür.
            } catch (e: AuthException) {
                onError(e.userMessage)
            } finally {
                _state.update { it.copy(task = null) }
            }
        }
    }

    class Factory(context: Context) : ViewModelProvider.Factory {
        private val app = context.applicationContext

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthViewModel(
            FirebaseAuthRepository.get(app),
            app.getSharedPreferences("PathAudioAuth", Context.MODE_PRIVATE)
        ) as T
    }

    private companion object { const val KEY_GUEST = "entered" }
}
