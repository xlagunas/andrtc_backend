package cat.xlagunas.andrtc.roster

import cat.xlagunas.andrtc.common.AuthenticationUtils
import cat.xlagunas.andrtc.common.MessageType
import cat.xlagunas.andrtc.push.PushMessageData
import cat.xlagunas.andrtc.push.PushNotificationService
import cat.xlagunas.andrtc.token.TokenService
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.Optional
import jakarta.servlet.http.HttpServletRequest

@RestController
@RequestMapping(value = ["/contact"])
class RosterController(
    private val rosterService: RosterService,
    private val tokenService: TokenService,
    private val pushNotificationService: PushNotificationService
) {

    @RequestMapping(value = ["/{contactId}"], method = [RequestMethod.PUT])
    @ResponseStatus(HttpStatus.CREATED)
    @Throws(ExistingRelationshipException::class)
    fun createRelationship(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable(name = "contactId") contactId: Long
    ) {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        rosterService.requestFriendship(userId, contactId)
        notifyFriendshipUpdate(contactId, MessageType.REQUEST_FRIENDSHIP)
    }

    @RequestMapping(value = ["/search/{name}"], method = [RequestMethod.GET])
    fun searchByUsername(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable(name = "name") username: String,
        request: HttpServletRequest
    ): List<JoinedRoster> =
        rosterService.search(AuthenticationUtils.getPrincipalId(principal), username)

    @RequestMapping(value = ["/{contactId}/accept"], method = [RequestMethod.POST])
    @ResponseStatus(HttpStatus.OK)
    fun acceptRelationship(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable("contactId") contactId: Long
    ) {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        rosterService.acceptFriendship(userId, contactId)
        notifyFriendshipUpdate(contactId, MessageType.ACCEPT_FRIENDSHIP)
    }

    @RequestMapping(value = ["/{contactId}/reject"], method = [RequestMethod.POST])
    @ResponseStatus(HttpStatus.OK)
    fun rejectRelationship(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable("contactId") contactId: Long
    ) {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        rosterService.rejectFriendship(userId, contactId)
        notifyFriendshipUpdate(contactId, MessageType.REJECT_FRIENDSHIP)
    }

    @RequestMapping(value = ["/{contactId}/update/{status}"], method = [RequestMethod.POST])
    @ResponseStatus(HttpStatus.OK)
    fun updateRelationship(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable("contactId") contactId: Long,
        @PathVariable("status") status: FriendshipStatus
    ) {
        rosterService.updateFriendshipStatus(AuthenticationUtils.getPrincipalId(principal), status)
    }

    @RequestMapping(value = ["/list", "/list/{filter}"], method = [RequestMethod.GET])
    fun getAllContacts(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable("filter") filter: Optional<FriendshipStatus>
    ): List<FriendDto> {
        val principalId = AuthenticationUtils.getPrincipalId(principal)

        if (filter.isPresent) {
            return rosterService.filterFriendsByStatus(principalId, filter.get())
        }

        return rosterService.getAllFriends(AuthenticationUtils.getPrincipalId(principal))
    }

    private fun notifyFriendshipUpdate(receiverId: Long, requestFriendship: MessageType) {
        pushNotificationService.sendPush(
            tokenService.getUsersToken(receiverId),
            PushMessageData(requestFriendship, emptyMap())
        )
    }
}
