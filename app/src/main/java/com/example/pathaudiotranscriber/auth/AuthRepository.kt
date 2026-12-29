package com.example.pathaudiotranscriber.auth

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

/**
 * Kimlik doğrulama sözleşmesi. Ekranlar yalnızca bunu bilir; sağlayıcı değişirse
 * sadece [FirebaseAuthRepository] yeniden yazılır.
 *
 * İşlevler başarısızlıkta [AuthException], hesap seçici kapatılırsa [AuthCancelledException] fırlatır.
 */
interface AuthRepository {
    /** İlk değer cihazdaki oturumdan eşzamanlı okunur: açılışta giriş ekranı yanıp sönmez. */
    val user: StateFlow<AuthUser?>

    suspend fun signIn(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)
    suspend fun signInWithGoogle(activity: Activity)
    suspend fun sendPasswordReset(email: String)
    suspend fun sendVerificationEmail()
    suspend fun refresh()
    suspend fun reauthenticate(password: String)
    suspend fun reauthenticateWithGoogle(activity: Activity)
    suspend fun updatePassword(newPassword: String)
    suspend fun deleteAccount()
    suspend fun signOut()
}
