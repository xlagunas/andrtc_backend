package cat.xlagunas.andrtc.roster

import cat.xlagunas.andrtc.user.UserDto

object RosterConverter {

    fun convert(userDto: UserDto, friendDto: FriendDto): Roster =
        Roster(
            id = friendDto.id,
            owner = userDto.id,
            contact = friendDto.id,
            relationStatus = friendDto.status?.name
        )

    fun convert(user: JoinedRoster): FriendDto =
        FriendDto(
            id = user.id,
            username = user.username,
            name = user.name,
            email = user.email,
            profilePic = user.profilePic,
            status = user.status?.let { FriendshipStatus.valueOf(it) }
        )
}
