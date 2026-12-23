package cat.xlagunas.andrtc.call

import com.fasterxml.jackson.annotation.JsonInclude

/** One entry of the WebRTC `iceServers` list. STUN needs no credentials. */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class IceServerDto(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null
)

data class IceServersDto(val iceServers: List<IceServerDto>)
