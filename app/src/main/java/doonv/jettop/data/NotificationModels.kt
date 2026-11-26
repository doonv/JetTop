package doonv.jettop.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PushRegistrationRequest(
    @SerialName("param2") val installationId: String,
    @SerialName("param1") val platform: String = "android"
)
