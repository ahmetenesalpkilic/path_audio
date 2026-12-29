package com.example.pathaudiotranscriber.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.pathaudiotranscriber.R
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Firebase'e özel tek dosya. */
class FirebaseAuthRepository(context: Context) : AuthRepository {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance().apply { setLanguageCode("tr") }
    private val credentialManager by lazy { CredentialManager.create(appContext) }

    private val _user = MutableStateFlow(auth.currentUser?.toAuthUser())
    override val user: StateFlow<AuthUser?> = _user.asStateFlow()

    init {
        // Depo uygulama ömrü boyunca tek örnektir, bu yüzden dinleyici kaldırılmaz.
        auth.addAuthStateListener { _user.value = it.currentUser?.toAuthUser() }
    }

    override suspend fun signIn(email: String, password: String): Unit = guarded {
        auth.signInWithEmailAndPassword(email, password).await()
        publish()
    }

    override suspend fun register(name: String, email: String, password: String): Unit = guarded {
        auth.createUserWithEmailAndPassword(email, password).await()
        val created = requireUser()
        // Hesap oluştu: ad veya doğrulama e-postası başarısız olsa da kayıt başarılı sayılır.
        optional {
            if (name.isNotBlank()) {
                created.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
            }
        }
        optional { created.sendEmailVerification().await() }
        publish()
    }

    override suspend fun signInWithGoogle(activity: Activity): Unit = guarded {
        auth.signInWithCredential(googleCredential(activity)).await()
        publish()
    }

    override suspend fun sendPasswordReset(email: String): Unit = guarded {
        auth.sendPasswordResetEmail(email).await()
    }

    override suspend fun sendVerificationEmail(): Unit = guarded {
        requireUser().sendEmailVerification().await()
    }

    override suspend fun refresh(): Unit = guarded {
        requireUser().reload().await()
        publish()
    }

    override suspend fun reauthenticate(password: String): Unit = guarded {
        val current = requireUser()
        val email = current.email ?: throw AuthException("Bu hesapta e-posta adresi yok.")
        current.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
    }

    override suspend fun reauthenticateWithGoogle(activity: Activity): Unit = guarded {
        requireUser().reauthenticate(googleCredential(activity)).await()
    }

    override suspend fun updatePassword(newPassword: String): Unit = guarded {
        requireUser().updatePassword(newPassword).await()
    }

    override suspend fun deleteAccount(): Unit = guarded {
        requireUser().delete().await()
        clearGoogleState()
        _user.value = null
    }

    override suspend fun signOut() {
        auth.signOut()
        clearGoogleState()
        _user.value = null
    }

    // --- Yardımcılar ---

    private fun publish() { _user.value = auth.currentUser?.toAuthUser() }

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw AuthException("Oturumun kapanmış. Yeniden giriş yap.")

    private suspend fun clearGoogleState() = optional {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
    }

    private suspend fun googleCredential(activity: Activity): AuthCredential {
        // default_web_client_id, google-services eklentisi tarafından google-services.json'dan üretilir.
        val option = GetSignInWithGoogleOption.Builder(activity.getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) throw AuthException("Google beklenmeyen bir yanıt verdi. E-posta ile giriş yapmayı dene.")
        return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
    }

    private suspend fun optional(block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.w(TAG, "İkincil adım atlandı: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            throw AuthCancelledException()
        } catch (e: Exception) {
            Log.w(TAG, "${e.javaClass.simpleName} ${(e as? FirebaseAuthException)?.errorCode.orEmpty()}")
            throw AuthException(messageFor(e), e)
        }
    }

    private fun messageFor(e: Exception): String = when (e) {
        is FirebaseNetworkException -> "İnternete ulaşılamadı. Bağlantını kontrol edip yeniden dene."
        is FirebaseTooManyRequestsException -> "Çok fazla deneme yapıldı. Birkaç dakika bekleyip yeniden dene."
        is NoCredentialException -> "Bu cihazda kullanılabilir bir Google hesabı bulunamadı. Cihaz ayarlarından hesap ekle veya e-posta ile devam et."
        is GetCredentialException -> "Google ile giriş tamamlanamadı. Google Play Hizmetleri'ni güncelleyip yeniden dene."
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                "Bilgiler eşleşmedi. Kontrol edip yeniden dene."
            "ERROR_INVALID_EMAIL" -> "E-posta adresi geçerli değil."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Bu e-posta ile bir hesap var. Giriş yapmayı veya şifreni sıfırlamayı dene."
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "Bu e-posta başka bir giriş yöntemiyle kayıtlı. O yöntemle giriş yap."
            "ERROR_WEAK_PASSWORD" -> "Bu şifre çok zayıf. Daha uzun bir şifre seç."
            "ERROR_USER_MISMATCH" -> "Farklı bir hesap seçtin. Bu oturumda kullandığın hesabı seç."
            "ERROR_USER_DISABLED" -> "Bu hesap devre dışı bırakılmış."
            "ERROR_REQUIRES_RECENT_LOGIN" -> "Güvenlik için kimliğini yeniden doğrula."
            "ERROR_USER_TOKEN_EXPIRED", "ERROR_INVALID_USER_TOKEN" -> "Oturumunun süresi doldu. Yeniden giriş yap."
            else -> "İşlem tamamlanamadı. Biraz sonra yeniden dene."
        }
        else -> "İşlem tamamlanamadı. Biraz sonra yeniden dene."
    }

    private fun FirebaseUser.toAuthUser(): AuthUser {
        val providers = providerData.map { it.providerId }
        return AuthUser(
            uid = uid,
            email = email,
            displayName = displayName,
            isEmailVerified = isEmailVerified,
            hasPassword = EmailAuthProvider.PROVIDER_ID in providers,
            hasGoogle = GoogleAuthProvider.PROVIDER_ID in providers
        )
    }

    companion object {
        private const val TAG = "PathAudioAuth"
        @Volatile private var instance: FirebaseAuthRepository? = null

        fun get(context: Context): FirebaseAuthRepository =
            instance ?: synchronized(this) {
                instance ?: FirebaseAuthRepository(context).also { instance = it }
            }
    }
}

/** Ek kütüphane gerektirmeden Play Services Task'ını coroutine'e çevirir. */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            task.isCanceled -> cont.cancel()
            error != null -> cont.resumeWithException(error)
            else -> cont.resume(task.result)
        }
    }
}
