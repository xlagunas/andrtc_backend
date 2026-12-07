package cat.xlagunas.andrtc.authentication

import java.io.Serializable

class TokenDto(val token: String) : Serializable {
    companion object {
        private const val serialVersionUID = 1250166508152483573L
    }
}
