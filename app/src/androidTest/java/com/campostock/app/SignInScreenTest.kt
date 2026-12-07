package com.campostock.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.UserRole
import com.campostock.feature.auth.AuthViewModel
import com.campostock.feature.auth.SignInScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignInScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun emptyCredentialsShowValidation() {
        showSignIn()

        compose.onNodeWithText("Iniciar sesión").performClick()

        compose.onNodeWithText("Ingresa un correo válido y tu contraseña.").assertIsDisplayed()
    }

    @Test
    fun invalidCredentialsShowResponseWithoutLeavingTheForm() {
        showSignIn()

        submit("incorrecta")

        compose.onNodeWithText("El correo o la contraseña son incorrectos.").assertIsDisplayed()
        compose.onNodeWithText("Iniciar sesión").assertIsDisplayed()
    }

    @Test
    fun successfulSignInExposesTheAuthenticatedAccount() {
        showSignIn()

        submit("clave-demo")

        compose.onNodeWithText("Sesión de vendedor@example.com").assertIsDisplayed()
    }

    private fun showSignIn() {
        val factory = viewModelFactory {
            initializer { AuthViewModel(DemoAuthRepository()) }
        }
        compose.setContent {
            val auth: AuthViewModel = viewModel(factory = factory)
            val form by auth.form.collectAsStateWithLifecycle()
            val state by auth.session.collectAsStateWithLifecycle()
            MaterialTheme {
                val current = state
                if (current is AuthState.SignedIn) {
                    Text("Sesión de ${current.account.email}")
                } else {
                    SignInScreen(form, auth::signIn)
                }
            }
        }
    }

    private fun submit(password: String) {
        compose.onNodeWithTag("auth_email").performTextInput("vendedor@example.com")
        compose.onNodeWithTag("auth_password").performTextInput(password)
        compose.onNodeWithText("Iniciar sesión").performClick()
    }
}

private class DemoAuthRepository : AuthRepository {
    private val mutableState = MutableStateFlow<AuthState>(AuthState.SignedOut)
    override val state = mutableState.asStateFlow()

    override suspend fun restore() = Unit

    override suspend fun signIn(email: String, password: String): AuthResult {
        if (password != "clave-demo") return AuthResult.INVALID_CREDENTIALS
        mutableState.value = AuthState.SignedIn(AuthAccount("id-demo", email, UserRole.SELLER))
        return AuthResult.SUCCESS
    }

    override suspend fun signOut() {
        mutableState.value = AuthState.SignedOut
    }
}
