package cat.xlagunas.andrtc.call

import cat.xlagunas.andrtc.user.ExistingUserException
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserTestBuilder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate

@SpringBootTest
class CallRepositoryImplTest {

    @Autowired
    lateinit var template: NamedParameterJdbcTemplate

    @Autowired
    lateinit var userRepositoryImpl: UserRepository

    @Autowired
    lateinit var jdbcTemplate: JdbcTemplate

    private var callerId: Long = 0
    private var calleeId: Long = 0
    private var anotherCalleeId: Long = 0
    private lateinit var callRepository: CallRepository

    @BeforeEach
    @Throws(ExistingUserException::class)
    fun setup() {
        callRepository = CallRepositoryImpl(template, ConferenceRowMapper())

        callerId = userRepositoryImpl.insertUser(UserTestBuilder.user)
        calleeId = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(12))
        anotherCalleeId = userRepositoryImpl.insertUser(UserTestBuilder.getUserWithId(25))
    }

    @Test
    fun createAndQueryCall() {
        val call = callRepository.createCall()

        assertThat(call.callId).isNotNull()
        val conference = callRepository.getConferenceById(call.callId)
        assertThat(conference).isNotNull()
        assertThat(conference.callId).isEqualTo(call.callId)
    }

    @Test
    fun addCallContactsInBatch() {
        val call = callRepository.createCall()
        callRepository.addCallContacts(call.callId, listOf(callerId), true, CallRepository.Status.ACCEPTED)
        callRepository.addCallContacts(call.callId, listOf(calleeId, anotherCalleeId), false, CallRepository.Status.UNATTENDED)
        callRepository.addCallContacts(call.callId, emptyList(), false, CallRepository.Status.UNATTENDED)

        assertThat(callRepository.getAttendees(call.callId, callerId)).hasSize(2)
    }

    @Test
    fun joinCall() {
        val call = callRepository.createCall()
        callRepository.updateCallContact(call.callId, calleeId, true, CallRepository.Status.ACCEPTED)
        callRepository.updateCallContact(call.callId, callerId, false, CallRepository.Status.UNATTENDED)
        callRepository.updateCallContact(call.callId, anotherCalleeId, false, CallRepository.Status.UNATTENDED)

        val totalUsersIncall = callRepository.getAttendees(call.callId, callerId)
        assertThat(totalUsersIncall).hasSize(2)
    }
}
