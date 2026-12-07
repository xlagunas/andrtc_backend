package cat.xlagunas.andrtc.call

import cat.xlagunas.andrtc.roster.RosterDto
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty

data class CallParticipantsDto @JsonCreator constructor(
    @JsonProperty("participants") val participants: List<RosterDto>
)
