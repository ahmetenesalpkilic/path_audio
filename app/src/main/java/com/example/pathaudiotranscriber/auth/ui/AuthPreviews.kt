package com.example.pathaudiotranscriber.auth.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.example.pathaudiotranscriber.auth.AuthPage
import com.example.pathaudiotranscriber.auth.AuthTask
import com.example.pathaudiotranscriber.auth.AuthUiState
import com.example.pathaudiotranscriber.auth.AuthUser
import com.example.pathaudiotranscriber.ui.theme.PathAudioTranscriberTheme

/** 8 patoloji temasının sırası: H&E, Prusya, Kongo, Karbon, Lam, PAS, Alcian, Kolloid. */
private class ThemeIndices : PreviewParameterProvider<Int> { override val values = (0..7).asSequence() }

@Preview(name = "Giriş, 8 tema", widthDp = 380, heightDp = 780)
@Composable
private fun LoginPreview(@PreviewParameter(ThemeIndices::class) theme: Int) =
    PathAudioTranscriberTheme(theme) { AuthScreen(AuthUiState(), AuthActions()) }

@Preview(name = "Giriş hatası, büyük yazı", widthDp = 330, heightDp = 820, fontScale = 1.3f)
@Composable
private fun LoginErrorPreview() = PathAudioTranscriberTheme(1) {
    AuthScreen(AuthUiState(email = "ad@hastane.com", error = "Bilgiler eşleşmedi. Kontrol edip yeniden dene."), AuthActions())
}

@Preview(name = "Kayıt, tablet yatay", widthDp = 1100, heightDp = 720)
@Composable
private fun RegisterWidePreview() = PathAudioTranscriberTheme(4) {
    AuthScreen(AuthUiState(page = AuthPage.Register, password = "Hematoksilen7", task = AuthTask.Email), AuthActions())
}

@Preview(name = "Hesap kartı, 8 tema", widthDp = 380)
@Composable
private fun AccountPreview(@PreviewParameter(ThemeIndices::class) theme: Int) = PathAudioTranscriberTheme(theme) {
    AccountCard(
        AuthUser("1", "deniz@hastane.com", "Deniz Yılmaz", isEmailVerified = theme % 2 == 0, hasPassword = true, hasGoogle = false),
        verifying = false, onSignIn = {}, onRegister = {}, onResend = {}, onCheck = {},
        onChangePassword = {}, onSignOut = {}, onDelete = {}, onPrivacy = {}
    )
}
