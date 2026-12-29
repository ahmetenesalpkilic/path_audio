package com.example.pathaudiotranscriber.auth

/** Oturum açmış kullanıcının arayüzde ihtiyaç duyulan özeti. Sağlayıcıya (Firebase) bağımlı değildir. */
data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val hasPassword: Boolean,
    val hasGoogle: Boolean
) {
    val label: String get() = displayName?.takeIf { it.isNotBlank() } ?: email ?: "PathAudio kullanıcısı"

    val initials: String
        get() = label.substringBefore('@').split(' ', '.', '_', '-')
            .filter { it.isNotBlank() }
            .let { parts -> if (parts.size > 1) listOf(parts.first(), parts.last()) else parts }
            .joinToString("") { it.take(1).uppercase(TURKISH) }
            .ifBlank { "P" }
}

internal val TURKISH: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")

/** Kullanıcıya gösterilebilir Türkçe mesaj taşıyan hata. */
class AuthException(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

/** Kullanıcı Google hesap seçicisini kapattı; hata olarak gösterilmez. */
class AuthCancelledException : Exception()

enum class AuthPage { Login, Register }

/** Aynı anda tek işlem çalışır; hangi düğmenin yükleniyor göstereceğini belirler. */
enum class AuthTask { Email, Google, Reset, Verification, ChangePassword, Reauthenticate, Delete }

/** Dalga formunun anlattığı durum. */
enum class SignalPhase { Idle, Loading, Error, Success }

data class AuthUiState(
    val user: AuthUser? = null,
    /** Ana uygulama açıldı mı (giriş yapıldı veya misafir olarak devam edildi). */
    val entered: Boolean = false,
    /** Giriş ekranı ana uygulamanın üzerinde görünüyor mu. */
    val authVisible: Boolean = true,
    val page: AuthPage = AuthPage.Login,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val privacyAccepted: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
    val privacyError: Boolean = false,
    val task: AuthTask? = null,
    val succeeded: Boolean = false,
    val error: String? = null,
    val resetSentTo: String? = null,
    val sheetError: String? = null
) {
    val busy: Boolean get() = task != null || succeeded
    val phase: SignalPhase
        get() = when {
            succeeded -> SignalPhase.Success
            task != null -> SignalPhase.Loading
            error != null -> SignalPhase.Error
            else -> SignalPhase.Idle
        }
}

/** İmmünohistokimya skoru gibi okunan şifre gücü. */
enum class PasswordScore(val level: Int, val code: String, val label: String) {
    Empty(0, "0", "En az 8 karakter kullan"),
    Weak(1, "1+", "Zayıf"),
    Medium(2, "2+", "Orta"),
    Strong(3, "3+", "Güçlü")
}

object AuthRules {
    const val MIN_PASSWORD = 8
    private val emailPattern = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(\\.[A-Za-z0-9\\-]+)*\\.[A-Za-z]{2,}$")

    fun emailError(value: String): String? = when {
        value.isBlank() -> "E-posta adresini yaz"
        !emailPattern.matches(value.trim()) -> "Adresi kontrol et. Örnek: ad@hastane.com"
        else -> null
    }

    fun newPasswordError(value: String): String? = when {
        value.isEmpty() -> "Bir şifre belirle"
        value.length < MIN_PASSWORD -> "Şifre en az $MIN_PASSWORD karakter olmalı"
        else -> null
    }

    fun score(value: String): PasswordScore {
        if (value.isEmpty()) return PasswordScore.Empty
        if (value.length < MIN_PASSWORD || value.toSet().size < 5) return PasswordScore.Weak
        val kinds = listOf<(Char) -> Boolean>(
            { it.isLowerCase() }, { it.isUpperCase() }, { it.isDigit() }, { !it.isLetterOrDigit() }
        ).count { rule -> value.any(rule) }
        return when {
            value.length >= 14 && kinds >= 2 -> PasswordScore.Strong
            value.length >= 10 && kinds >= 3 -> PasswordScore.Strong
            kinds >= 2 || value.length >= 12 -> PasswordScore.Medium
            else -> PasswordScore.Weak
        }
    }
}
