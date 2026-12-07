package cat.xlagunas.andrtc.roster

data class RosterDto(
    val id: Long = 0,
    val owner: Long = 0,
    val contact: Long = 0,
    val relationStatus: String? = null
)
