package doonv.jettop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PupilCardSettingsRepository(
    private val api: WebtopApi = ApiClient.api,
    val cache: FileCache<PupilCardSettings>,
    private val yearCache: FileCache<Map<Int, PupilCardSettings>>
) {
    val events: StateFlow<Cached<PupilCardSettings>?> field =
    MutableStateFlow<Cached<PupilCardSettings>?>(null)

    fun loadBlocking(): Cached<PupilCardSettings>? {
        yearSettings.value = yearCache.loadBlocking()?.data.orEmpty()
        val cached = cache.loadBlocking()
        if (cached != null) events.value = cached
        return cached
    }

    suspend fun refresh(login: LoginData): Cached<PupilCardSettings> = withContext(Dispatchers.IO) {
        val data = api.getPupilCardSettings(
            PupilCardSettingsRequest(),
            login.cookie()
        ).dataOrThrow()

        val cached = Cached(
            data = data,
            updatedAt = System.currentTimeMillis()
        )
        saveYear(data.currentStudyYear, data)
        cache.save(cached)
        events.value = cached
        cached
    }

    private val yearSettings = MutableStateFlow<Map<Int, PupilCardSettings>>(emptyMap())
    private val yearCacheMutex = Mutex()

    private suspend fun saveYear(year: Int, settings: PupilCardSettings) {
        yearCacheMutex.withLock {
            val updated = yearSettings.value + (year to settings)
            yearCache.save(Cached(updated, System.currentTimeMillis()))
            yearSettings.value = updated
        }
    }

    suspend fun settingsForYear(login: LoginData, year: Int): PupilCardSettings {
        val data = api.getPupilCardSettings(
            PupilCardSettingsRequest(studyYear = year),
            login.cookie()
        ).dataOrThrow()
        saveYear(year, data)
        return data
    }

    fun cachedSettingsForYear(year: Int): PupilCardSettings? = yearSettings.value[year]

    suspend fun clear() {
        yearCacheMutex.withLock {
            yearSettings.value = emptyMap()
            yearCache.clear()
        }
        cache.clear()
        events.value = null
    }
}
