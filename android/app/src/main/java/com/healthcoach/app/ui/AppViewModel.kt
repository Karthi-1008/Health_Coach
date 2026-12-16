package com.healthcoach.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.healthcoach.app.HealthApp
import com.healthcoach.app.core.Category
import com.healthcoach.app.core.ChatLine
import com.healthcoach.app.core.Core
import com.healthcoach.app.core.CoreException
import com.healthcoach.app.core.Dashboard
import com.healthcoach.app.core.Factor
import com.healthcoach.app.core.FoodDbStatus
import com.healthcoach.app.core.History
import com.healthcoach.app.core.Logged
import com.healthcoach.app.core.Meal
import com.healthcoach.app.core.Profile
import com.healthcoach.app.core.ProviderInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Stage { Loading, Onboarding, Provider, Home }

data class UiState(
    val stage: Stage = Stage.Loading,
    val profile: Profile? = null,
    val editingProfile: Boolean = false,
    val savingProfile: Boolean = false,
    val providers: List<ProviderInfo> = emptyList(),
    val connectedProviderId: String = "",
    val canCancelProvider: Boolean = false,
    val connecting: Boolean = false,
    val dashboard: Dashboard? = null,
    val meals: List<Meal> = emptyList(),
    val messages: List<ChatLine> = emptyList(),
    val lastLogged: List<Logged> = emptyList(),
    val sending: Boolean = false,
    val targetsStatus: String? = null,
    val error: String? = null,
    val showChat: Boolean = false,
    val showSettings: Boolean = false,
    val selected: Factor? = null,
    val selectedHistory: History? = null,
    val sheetCategory: Category? = null,
    val usdaKey: String = "",
    val foodDb: FoodDbStatus? = null,
    val usdaChecking: Boolean = false,
    val usdaMessage: String? = null,
    val remindersEnabled: Boolean = true,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs get() = (getApplication<Application>() as HealthApp).prefs

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    /** Every AI reply, so the chat screen can read it aloud when the user spoke. */
    private val _replies = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val replies: SharedFlow<String> = _replies.asSharedFlow()

    init {
        bootstrap()
    }

    // ---------- startup ----------

    private fun bootstrap() {
        viewModelScope.launch {
            try {
                Core.setContext(prefs.usdaKey)
                val dbStatus = runCatching { Core.foodDbStatus() }.getOrNull()
                _ui.update { it.copy(usdaKey = prefs.usdaKey, foodDb = dbStatus, remindersEnabled = prefs.remindersEnabled) }
                val profile = Core.profile()
                if (profile == null) {
                    _ui.update { it.copy(stage = Stage.Onboarding) }
                    return@launch
                }
                _ui.update { it.copy(profile = profile) }
                val key = prefs.apiKey
                val restored = if (key.isNotEmpty()) Core.restore(key) else null
                if (restored?.connected == true) {
                    _ui.update { it.copy(stage = Stage.Home, connectedProviderId = restored.providerId) }
                    loadProviders()
                    loadChat()
                    loadDashboard()
                } else {
                    loadProviders()
                    _ui.update { it.copy(stage = Stage.Provider) }
                }
            } catch (e: Exception) {
                _ui.update { it.copy(stage = Stage.Onboarding, error = e.message) }
            }
        }
    }

    fun onResume() {
        if (_ui.value.stage == Stage.Home) {
            viewModelScope.launch {
                runCatching { Core.setContext(prefs.usdaKey) }
                loadFoodDb()
                loadDashboard()
            }
        }
    }

    private suspend fun loadProviders() {
        runCatching { Core.providers() }.onSuccess { list -> _ui.update { it.copy(providers = list) } }
    }

    private suspend fun loadChat() {
        runCatching { Core.chatHistory(40) }.onSuccess { h -> _ui.update { it.copy(messages = h) } }
    }

    private suspend fun loadFoodDb() {
        runCatching { Core.foodDbStatus() }.onSuccess { s -> _ui.update { it.copy(foodDb = s) } }
    }

    private suspend fun loadDashboard() {
        try {
            val d = Core.dashboard()
            val m = Core.meals()
            _ui.update { it.copy(dashboard = d, meals = m) }
        } catch (e: CoreException) {
            _ui.update { it.copy(error = e.message) }
        }
    }

    // ---------- onboarding and profile ----------

    fun saveProfile(p: Profile) {
        viewModelScope.launch {
            _ui.update { it.copy(savingProfile = true, error = null) }
            try {
                val saved = Core.saveProfile(p)
                val connected = _ui.value.connectedProviderId.isNotEmpty()
                _ui.update { it.copy(profile = saved, savingProfile = false, editingProfile = false) }
                if (connected) {
                    _ui.update { it.copy(stage = Stage.Home, showSettings = false) }
                    loadDashboard()
                    refreshTargets()
                } else {
                    loadProviders()
                    _ui.update { it.copy(stage = Stage.Provider, canCancelProvider = false) }
                }
            } catch (e: CoreException) {
                _ui.update { it.copy(savingProfile = false, error = e.message) }
            }
        }
    }

    fun editProfile() = _ui.update { it.copy(stage = Stage.Onboarding, editingProfile = true, showSettings = false, error = null) }

    fun cancelEditProfile() = _ui.update { it.copy(stage = Stage.Home, editingProfile = false, error = null) }

    // ---------- provider ----------

    fun changeProvider() {
        viewModelScope.launch {
            loadProviders()
            _ui.update {
                it.copy(stage = Stage.Provider, showSettings = false, error = null, canCancelProvider = it.connectedProviderId.isNotEmpty())
            }
        }
    }

    fun cancelProvider() = _ui.update { it.copy(stage = Stage.Home, error = null) }

    fun connect(providerId: String, key: String) {
        viewModelScope.launch {
            _ui.update { it.copy(connecting = true, error = null) }
            try {
                val r = Core.connect(providerId, key)
                prefs.apiKey = key.trim()
                _ui.update { it.copy(connecting = false, connectedProviderId = r.providerId, stage = Stage.Home, showSettings = false) }
                loadChat()
                loadDashboard()
                refreshTargets()
            } catch (e: CoreException) {
                // A failed attempt clears the live session in the core; bring the previous provider back.
                if (_ui.value.connectedProviderId.isNotEmpty() && prefs.apiKey.isNotEmpty()) {
                    runCatching { Core.restore(prefs.apiKey) }
                }
                _ui.update { it.copy(connecting = false, error = e.message) }
            }
        }
    }

    /** Asks the AI (grounded by a web search) to adjust the daily targets for this person. */
    fun refreshTargets() {
        viewModelScope.launch {
            _ui.update { it.copy(targetsStatus = "Looking up your daily targets…") }
            try {
                val r = Core.refreshTargets()
                _ui.update {
                    it.copy(targetsStatus = if (r.updated > 0) "Your targets are tuned to your profile (${r.updated} adjusted)." else "Your targets are up to date.")
                }
                loadDashboard()
            } catch (e: CoreException) {
                _ui.update { it.copy(targetsStatus = "Using standard targets for now. ${e.message}") }
            }
            delay(7000)
            _ui.update { it.copy(targetsStatus = null) }
        }
    }

    // ---------- chat ----------

    fun send(text: String, via: String = "text") {
        val clean = text.trim()
        if (clean.isEmpty() || _ui.value.sending) return
        val now = System.currentTimeMillis() / 1000
        _ui.update { it.copy(messages = it.messages + ChatLine("user", clean, now), sending = true, lastLogged = emptyList(), error = null) }
        viewModelScope.launch {
            try {
                val r = Core.chat(clean, via)
                _ui.update {
                    it.copy(
                        messages = it.messages + ChatLine("assistant", r.reply, System.currentTimeMillis() / 1000),
                        lastLogged = r.logged,
                        sending = false,
                    )
                }
                _replies.emit(r.reply)
                loadFoodDb()
                if (r.logged.isNotEmpty() || r.lifestyleLogged.isNotEmpty()) loadDashboard()
            } catch (e: CoreException) {
                val msg = e.message ?: "Something went wrong."
                _ui.update {
                    it.copy(messages = it.messages + ChatLine("assistant", msg, System.currentTimeMillis() / 1000), sending = false)
                }
                _replies.emit(msg)
                if (e.kind == "bad_key") changeProvider()
            }
        }
    }

    // ---------- dashboard actions ----------

    fun openFactor(f: Factor) {
        _ui.update { it.copy(selected = f, selectedHistory = null) }
        viewModelScope.launch {
            runCatching { Core.history(f.id, 7) }.onSuccess { h ->
                _ui.update { s -> if (s.selected?.id == f.id) s.copy(selectedHistory = h) else s }
            }
        }
    }

    fun closeFactor() = _ui.update { it.copy(selected = null, selectedHistory = null) }
    fun showCategory(c: Category) = _ui.update { it.copy(sheetCategory = c) }
    fun hideCategory() = _ui.update { it.copy(sheetCategory = null) }

    fun deleteMeal(id: Long) {
        viewModelScope.launch {
            runCatching { Core.deleteMeal(id) }
            loadDashboard()
        }
    }

    fun updateMeal(id: Long, grams: Double) {
        viewModelScope.launch {
            try {
                Core.updateMeal(id, grams)
            } catch (e: CoreException) {
                _ui.update { it.copy(error = e.message) }
            }
            loadDashboard()
        }
    }

    fun logLifestyle(kind: String, value: Double) {
        viewModelScope.launch {
            try {
                Core.logLifestyle(kind, value)
            } catch (e: CoreException) {
                _ui.update { it.copy(error = e.message) }
            }
            loadDashboard()
        }
    }

    // ---------- navigation and settings ----------

    fun openChat() = _ui.update { it.copy(showChat = true) }
    fun closeChat() = _ui.update { it.copy(showChat = false) }
    fun openSettings() = _ui.update { it.copy(showSettings = true) }
    fun closeSettings() = _ui.update { it.copy(showSettings = false) }
    fun dismissError() = _ui.update { it.copy(error = null) }

    fun setUsdaKey(key: String) {
        val clean = key.trim()
        prefs.usdaKey = clean
        _ui.update { it.copy(usdaKey = clean, usdaChecking = true, usdaMessage = null) }
        viewModelScope.launch {
            try {
                // Sending a new key also clears cached AI estimates, so old foods are looked up again.
                Core.setContext(clean)
                val r = Core.foodDbCheck()
                _ui.update { it.copy(foodDb = r, usdaChecking = false, usdaMessage = r.message) }
            } catch (e: Exception) {
                _ui.update { it.copy(usdaChecking = false, usdaMessage = e.message ?: "Could not check the key.") }
            }
        }
    }

    fun checkFoodDb() {
        _ui.update { it.copy(usdaChecking = true, usdaMessage = null) }
        viewModelScope.launch {
            try {
                val r = Core.foodDbCheck()
                _ui.update { it.copy(foodDb = r, usdaChecking = false, usdaMessage = r.message) }
            } catch (e: Exception) {
                _ui.update { it.copy(usdaChecking = false, usdaMessage = e.message ?: "Could not check the key.") }
            }
        }
    }

    fun setReminders(enabled: Boolean) {
        prefs.remindersEnabled = enabled
        _ui.update { it.copy(remindersEnabled = enabled) }
    }

    fun markNotificationsAsked() {
        prefs.askedNotifications = true
    }

    val askedNotifications: Boolean get() = prefs.askedNotifications
}
