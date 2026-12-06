package doonv.jettop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class DisciplineEventsRepository(
    private val api: WebtopApi = ApiClient.api,
    val cache: FileCache<DisciplineEvents>
) {
    val events: StateFlow<Cached<DisciplineEvents>?> field =
        MutableStateFlow<Cached<DisciplineEvents>?>(null)

    fun loadBlocking(): Cached<DisciplineEvents>? {
        val cached = cache.loadBlocking()
        if (cached != null) events.value = cached
        return cached
    }

    suspend fun refresh(login: LoginData): Cached<DisciplineEvents> = withContext(Dispatchers.IO) {
        val data = api.getDisciplineEvents(
            DisciplineEventsRequest(studentID = login.userId),
            login.cookie()
        ).dataOrThrow()

        val cached = Cached(
            data = data,
            updatedAt = System.currentTimeMillis()
        )
        cache.save(cached)
        events.value = cached
        cached
    }

    suspend fun clear() {
        cache.clear()
        events.value = null
    }
}
