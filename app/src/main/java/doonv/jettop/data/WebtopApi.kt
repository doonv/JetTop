package doonv.jettop.data

import android.os.Build
import doonv.jettop.BuildConfig
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

object ApiConfig {
    const val BASE_URL = "https://webtopserver.smartschool.co.il/"
    const val TYPE_VIEW = 1
    const val INBOX_PAGE_SIZE = 30
}

interface WebtopApi {
    @POST("server/api/user/LoginByUserNameAndPassword")
    suspend fun login(@Body body: LoginRequest): ApiResponse<LoginData>

    /**
     * Get the current weekly schedule.
     *
     * @return an empty week on token expiry.
     */
    @POST("server/api/shotef/ShotefSchedualeData")
    suspend fun getSchedule(
        @Body body: ScheduleRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<List<DaySchedule>>

    /**
     * @return if the current `webToken` in `cookie` is valid.
     */
    @POST("server/api/dashboard/CheckToken")
    suspend fun checkToken(
        @Header("Cookie") cookie: String
    ): ApiResponse<Boolean>

    @POST("server/api/Menu/GetMenuCounters")
    suspend fun getMenuCounters(
        @Header("Cookie") cookie: String
    ): ApiResponse<MenuCounters>

    /**
     * Gets a list of up to 30 messages from your inbox.
     *
     * While this request has a search query field, there's also a dedicated search endpoint, from
     * my research that endpoint only searches in the titles of messages, while this does.
     *
     * @throws [retrofit2.HttpException] with code 401 on token expiry.
     */
    @POST("server/api/messageBox/GetMessagesInbox")
    suspend fun getMessagesInbox(
        @Body body: MessagesInboxRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<List<InboxMessage>>

    /**
     * Gets a specific message's details. Also marks it as read.
     */
    @POST("server/api/messageBox/GetMessagesInboxData")
    suspend fun getMessage(
        @Body body: MessageDetailsRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<MessageDetails>

    /**
     * Gets the available pupil card modules, divisions, and children for a study year.
     */
    @POST("server/api/PupilCard/GetSettingsList")
    suspend fun getPupilCardSettings(
        @Body body: PupilCardSettingsRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<PupilCardSettings>

    /**
     * Gets the discipline events for this year.
     *
     * There's also `server/api/dashboard/GetPupilDiciplineEvents` but it seems about the same.
     * Though more research about how it behaves when there a lot of events is needed.
     */
    @POST("server/api/PupilCard/GetPupilDiciplineEvents")
    suspend fun getDisciplineEvents(
        @Body body: DisciplineEventsRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<DisciplineEvents>

    @POST("server/api/PupilCard/GetPupilGrades")
    suspend fun getGrades(
        @Body body: GradesRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<List<Grade>>

    @POST("server/api/user/setRegistrationId")
    suspend fun registerNotifications(
        @Body body: PushRegistrationRequest,
        @Header("Cookie") cookie: String
    ): ApiResponse<Boolean?>
}

/**
 * Converts all fields in the annotated class to PascalCase when serialized.
 */
// TODO: yknow I never actually checked if the server cares about case
//       I might be doing this for nothing
@OptIn(ExperimentalSerializationApi::class)
@SerialInfo
@Target(AnnotationTarget.CLASS)
annotation class PascalCase

object ApiClient {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
        namingStrategy = JsonNamingStrategy { descriptor, _, serialName ->
            if (descriptor.annotations.any { it is PascalCase })
                serialName.replaceFirstChar { it.uppercaseChar() }
            else serialName
        }
    }

    private val http = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        // It seems WebTop only accepts UAs that:
                        // - Start with "Mozilla/"
                        // - Are at least 40 characters long
                        "Mozilla/5.0 JetTop/${BuildConfig.VERSION_NAME} " +
                                "(Android ${Build.VERSION.RELEASE}; rev ${BuildConfig.GIT_REV}; +https://github.com/doonv/JetTop)"
                    )
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("language", "he")
                    .build()
            )
        }
        .build()

    val api: WebtopApi = Retrofit.Builder()
        .baseUrl(ApiConfig.BASE_URL)
        .client(http)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(WebtopApi::class.java)
}
