package com.campostock.feature.auth

import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val account = AuthAccount("demo", "vendedor.demo+campo@example.com", UserRole.SELLER)
    private val repository = FakeAuthRepository(account)

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun restoresExistingSessionOnCreation() = runTest(dispatcher) {
        repository.restoredState = AuthState.SignedIn(account)

        val viewModel = AuthViewModel(repository)

        assertTrue(viewModel.form.value.busy)
        assertEquals(AuthState.Restoring, viewModel.session.value)
        viewModel.restoreSession()
        runCurrent()

        assertEquals(1, repository.restoreCalls)
        assertEquals(AuthState.SignedIn(account), viewModel.session.value)
        assertEquals(AuthFormState(), viewModel.form.value)
    }

    @Test
    fun retriesRestoreAfterFailure() = runTest(dispatcher) {
        repository.restoreFailure = IllegalStateException("demo failure")
        val viewModel = AuthViewModel(repository)
        runCurrent()

        val error = AuthFormState(message = "No se pudo recuperar la sesión.")
        assertEquals(error, viewModel.form.value)
        assertEquals(AuthState.Restoring, viewModel.session.value)

        repository.restoreFailure = null
        viewModel.restoreSession()
        assertTrue(viewModel.form.value.busy)
        runCurrent()

        assertEquals(2, repository.restoreCalls)
        assertEquals(AuthState.SignedOut, viewModel.session.value)
        assertEquals(AuthFormState(), viewModel.form.value)
    }

    @Test
    fun rejectsInvalidEmailAndBlankPassword() = runTest(dispatcher) {
        val viewModel = AuthViewModel(repository)
        runCurrent()
        val invalidForm = AuthFormState(message = "Ingresa un correo válido y tu contraseña.")

        viewModel.signIn("correo@sin-dominio", "demo-password")
        assertEquals(invalidForm, viewModel.form.value)
        viewModel.signIn(account.email, "   ")
        assertEquals(invalidForm, viewModel.form.value)
        runCurrent()

        assertTrue(repository.signInCalls.isEmpty())
        assertEquals(AuthState.SignedOut, viewModel.session.value)
    }

    @Test
    fun trimsEmailAndIgnoresDuplicateSubmissionWhileBusy() = runTest(dispatcher) {
        val viewModel = AuthViewModel(repository)
        runCurrent()

        viewModel.signIn(" ${account.email} ", "demo-password")
        assertEquals(AuthFormState(busy = true), viewModel.form.value)
        viewModel.signIn("another@example.com", "other-password")
        runCurrent()

        assertEquals(listOf(account.email to "demo-password"), repository.signInCalls)
        assertEquals(AuthState.SignedIn(account), viewModel.session.value)
        assertEquals(AuthFormState(), viewModel.form.value)
    }

    @Test
    fun explainsSignInFailuresAndAllowsRetry() = runTest(dispatcher) {
        val viewModel = AuthViewModel(repository)
        runCurrent()

        val errors = mapOf(
            AuthResult.INVALID_CREDENTIALS to "El correo o la contraseña son incorrectos.",
            AuthResult.UNASSIGNED_ROLE to "Tu cuenta aún no tiene un rol en CampoStock.",
            AuthResult.NETWORK_UNAVAILABLE to "Sin conexión. Intenta de nuevo con internet.",
            AuthResult.SERVICE_UNAVAILABLE to "El acceso no está disponible en este momento."
        )
        for ((result, message) in errors) {
            repository.signInResult = result
            viewModel.signIn(account.email, "demo-password")
            assertEquals(AuthFormState(busy = true), viewModel.form.value)
            runCurrent()

            assertEquals(result.name, AuthFormState(message = message), viewModel.form.value)
            assertEquals(AuthState.SignedOut, viewModel.session.value)
        }

        repository.signInResult = AuthResult.SUCCESS
        viewModel.signIn(account.email, "demo-password")
        runCurrent()

        assertEquals(AuthState.SignedIn(account), viewModel.session.value)
        assertEquals(AuthFormState(), viewModel.form.value)
    }

    @Test
    fun reportsUnexpectedSignInFailure() = runTest(dispatcher) {
        repository.signInFailure = IllegalStateException("demo failure")
        val viewModel = AuthViewModel(repository)
        runCurrent()

        viewModel.signIn(account.email, "demo-password")
        runCurrent()

        assertEquals(AuthFormState(message = "No se pudo iniciar sesión."), viewModel.form.value)
        assertEquals(AuthState.SignedOut, viewModel.session.value)
    }

    @Test
    fun retriesSignOutAndIgnoresDuplicateRequestWhileBusy() = runTest(dispatcher) {
        repository.restoredState = AuthState.SignedIn(account)
        repository.signOutFailure = IllegalStateException("demo failure")
        val viewModel = AuthViewModel(repository)
        runCurrent()

        viewModel.signOut()
        runCurrent()

        val error = AuthFormState(message = "No se pudo cerrar la sesión. Intenta de nuevo.")
        assertEquals(error, viewModel.form.value)
        assertEquals(AuthState.SignedIn(account), viewModel.session.value)

        repository.signOutFailure = null
        viewModel.signOut()
        assertTrue(viewModel.form.value.busy)
        viewModel.signOut()
        runCurrent()

        assertEquals(2, repository.signOutCalls)
        assertEquals(AuthState.SignedOut, viewModel.session.value)
        assertEquals(AuthFormState(), viewModel.form.value)
    }

    private class FakeAuthRepository(private val account: AuthAccount) : AuthRepository {
        override val state = MutableStateFlow<AuthState>(AuthState.Restoring)

        var restoredState: AuthState = AuthState.SignedOut
        var restoreFailure: Exception? = null
        var signInResult = AuthResult.SUCCESS
        var signInFailure: Exception? = null
        var signOutFailure: Exception? = null
        var restoreCalls = 0
        val signInCalls = mutableListOf<Pair<String, String>>()
        var signOutCalls = 0

        override suspend fun restore() {
            restoreCalls++
            restoreFailure?.let { throw it }
            state.value = restoredState
        }

        override suspend fun signIn(email: String, password: String): AuthResult {
            signInCalls += email to password
            signInFailure?.let { throw it }
            if (signInResult == AuthResult.SUCCESS) {
                state.value = AuthState.SignedIn(account)
            }
            return signInResult
        }

        override suspend fun signOut() {
            signOutCalls++
            signOutFailure?.let { throw it }
            state.value = AuthState.SignedOut
        }
    }
}
