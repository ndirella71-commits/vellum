package com.vellum.reader.ui.screens.zlib

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.zlib.ZlibAuthRepository
import com.vellum.reader.data.provider.zlib.ZlibLoginResult
import com.vellum.reader.data.provider.zlib.ZlibSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZlibLoginUiState(
    val email: String = "",
    val password: String = "",
    val code: String = "",
    val personalDomain: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val fieldError: String? = null,
    val needsCode: Boolean = false,
    val needsPersonalDomain: Boolean = false,
    val networkError: Boolean = false,
)

class ZlibLoginViewModel(
    private val authRepository: ZlibAuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ZlibLoginUiState())
    val uiState: StateFlow<ZlibLoginUiState> = _state.asStateFlow()

    private val _done = MutableSharedFlow<ZlibSession>(extraBufferCapacity = 1)
    val done: SharedFlow<ZlibSession> = _done.asSharedFlow()

    private var partialSession: ZlibSession? = null

    fun onEmailChange(value: String) {
        _state.update { it.copy(email = value, fieldError = null, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, fieldError = null, error = null) }
    }

    fun onCodeChange(value: String) {
        _state.update { it.copy(code = value, error = null) }
    }

    fun onPersonalDomainChange(value: String) {
        _state.update { it.copy(personalDomain = value, error = null) }
    }

    /** One explicit POST to /eapi/user/login per user tap. No auto-retry. */
    fun submit() {
        val state = _state.value
        if (state.loading) return
        _state.update { it.copy(loading = true, error = null, fieldError = null, networkError = false) }
        viewModelScope.launch {
            val result = authRepository.login(
                email = state.email,
                password = state.password,
                code = if (state.needsCode) state.code else null,
            )
            handle(result)
        }
    }

    fun retryNetwork() {
        if (_state.value.loading) return
        submit()
    }

    fun submitPersonalDomain(skip: Boolean) {
        val partial = partialSession ?: return
        val state = _state.value
        if (state.loading) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = authRepository.saveWithPersonalDomain(
                partial = partial,
                personalDomain = if (skip) "" else state.personalDomain,
            )
            handle(result)
        }
    }

    private fun handle(result: ZlibLoginResult) {
        when (result) {
            is ZlibLoginResult.Success -> {
                partialSession = null
                // Password and code are wiped from memory after a successful sign-in.
                _state.update {
                    it.copy(
                        loading = false,
                        password = "",
                        code = "",
                        error = null,
                        fieldError = null,
                        needsCode = false,
                        needsPersonalDomain = false,
                    )
                }
                _done.tryEmit(result.session)
            }
            is ZlibLoginResult.NeedsPersonalDomain -> {
                partialSession = result.partial
                _state.update {
                    it.copy(
                        loading = false,
                        needsPersonalDomain = true,
                        personalDomain = result.partial.personalDomain,
                        error = null,
                        fieldError = null,
                    )
                }
            }
            is ZlibLoginResult.InvalidCredentials -> _state.update {
                it.copy(loading = false, fieldError = result.message, error = null, password = "")
            }
            is ZlibLoginResult.RateLimited -> _state.update {
                it.copy(loading = false, error = result.message, fieldError = null, networkError = false)
            }
            is ZlibLoginResult.Challenge -> _state.update {
                it.copy(loading = false, error = result.message, fieldError = null, networkError = false)
            }
            is ZlibLoginResult.TwoFactorRequired -> _state.update {
                it.copy(loading = false, needsCode = true, error = result.message, code = "")
            }
            is ZlibLoginResult.NetworkError -> _state.update {
                it.copy(loading = false, error = result.message, networkError = true)
            }
            is ZlibLoginResult.Error -> _state.update {
                it.copy(loading = false, error = result.message, fieldError = null, networkError = false)
            }
        }
    }
}
