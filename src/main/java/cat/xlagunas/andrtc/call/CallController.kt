package cat.xlagunas.andrtc.call

import cat.xlagunas.andrtc.common.AuthenticationUtils
import cat.xlagunas.andrtc.common.MessageType
import cat.xlagunas.andrtc.push.PushMessageData
import cat.xlagunas.andrtc.push.PushNotificationService
import cat.xlagunas.andrtc.token.TokenService
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/call")
class CallController(
    private val tokenService: TokenService,
    private val pushNotificationService: PushNotificationService,
    private val callService: CallService,
    private val iceServerService: IceServerService
) {

    @RequestMapping(value = ["/ice-servers"], method = [RequestMethod.GET])
    fun getIceServers(principal: UsernamePasswordAuthenticationToken): IceServersDto =
        IceServersDto(iceServerService.iceServersFor(AuthenticationUtils.getPrincipalId(principal)))

    @RequestMapping(value = ["/"], method = [RequestMethod.PUT])
    fun createCall(
        principal: UsernamePasswordAuthenticationToken,
        @RequestBody callParticipantsDto: CallParticipantsDto
    ): CallDto {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        val contacts = callParticipantsDto.participants.map { it.id }
        val callDto = callService.createCall(userId, contacts)

        val messageData = PushMessageData(MessageType.CREATE_CALL, mapOf("content" to callDto, "senderId" to userId))

        pushNotificationService.sendPush(tokenService.getUsersToken(contacts), messageData)
        return callDto
    }

    @RequestMapping(value = ["/{callId}/join"], method = [RequestMethod.POST])
    fun acceptCall(principal: UsernamePasswordAuthenticationToken, @PathVariable("callId") callId: String) {
        val userId = AuthenticationUtils.getPrincipalId(principal)

        callService.acceptCall(userId, callId)
        val callParticipantIdList = callService.getCallDetails(userId, callId).map { it.id }

        val messageData = PushMessageData(MessageType.ACCEPT_CALL, mapOf("senderId" to userId))

        val pushTokens = tokenService.getUsersToken(callParticipantIdList)
        pushNotificationService.sendPush(pushTokens, messageData)
    }

    @RequestMapping(value = ["/{callId}/reject"], method = [RequestMethod.POST])
    fun rejectCall(principal: UsernamePasswordAuthenticationToken, @PathVariable("callId") callId: String) {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        callService.rejectCall(userId, callId)
        val callParticipantIdList = callService.getCallDetails(userId, callId).map { it.id }

        val messageData = PushMessageData(MessageType.REJECT_CALL, mapOf("senderId" to userId))

        pushNotificationService.sendPush(tokenService.getUsersToken(callParticipantIdList), messageData)
    }

    @RequestMapping(value = ["/{callId}/attendees"], method = [RequestMethod.GET])
    fun getCallAttendees(
        principal: UsernamePasswordAuthenticationToken,
        @PathVariable("callId") callId: String
    ): List<CallDetailsDto> {
        val userId = AuthenticationUtils.getPrincipalId(principal)
        return callService.getCallDetails(userId, callId)
    }

    // Without a reason on purpose: a reason goes through /error, which answers 401 instead.
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(CallNotFoundException::class)
    fun callNotFound() {
    }
}
