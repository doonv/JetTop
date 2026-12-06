package doonv.jettop.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import doonv.jettop.data.ApiClient
import doonv.jettop.data.LoginData
import doonv.jettop.data.loginDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MenuCountersViewModel(app: Application) : AndroidViewModel(app) {
    private val store = app.applicationContext.loginDataStore

    val unreadMessages: StateFlow<Int?> field = MutableStateFlow<Int?>(null)

    init {
        viewModelScope.launch {
            store.data.distinctUntilChanged().collect { loginData ->
                if (loginData == null) {
                    unreadMessages.value = null
                    return@collect
                }
                fetch(loginData)
            }
        }
    }

    private suspend fun fetch(loginData: LoginData) {
        try {
            val resp = ApiClient.api.getMenuCounters(loginData.cookie())
            if (resp.status)
                unreadMessages.value = resp.data.unreadMessages
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val login = store.data.first() ?: run {
                unreadMessages.value = null
                return@launch
            }
            fetch(login)
        }
    }

    /**
     * Mark a message as read, decrementing the counter
     */
    fun markOneRead() {
        unreadMessages.update { it?.minus(1)?.coerceAtLeast(0) }
    }
}
