package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.token.Token
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Captor
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations

class PushNotificationServiceImplTest {

    @Mock
    lateinit var pushNotificationRepository: PushNotificationRepository

    @Mock
    lateinit var pushMessageData: PushMessageData

    @Captor
    lateinit var pushMessageArgumentCaptor: ArgumentCaptor<PushMessage>

    private lateinit var pushNotificationService: PushNotificationService

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        pushNotificationService = PushNotificationServiceImpl(pushNotificationRepository)
    }

    @Test
    fun sendPush() {
        val fakeUserId = 1L
        val fakeTokenList = listOf(Token(0, fakeUserId, "ABCD", "android"))
        val pushMessage = PushMessage(listOf("ABCD"), pushMessageData)

        pushNotificationService.sendPush(fakeTokenList.map { it.value }, pushMessageData)

        verify(pushNotificationRepository).sendPush(capture(pushMessageArgumentCaptor))
        assertThat(pushMessageArgumentCaptor.value).isEqualToComparingFieldByField(pushMessage)
    }

    private fun <T> capture(argumentCaptor: ArgumentCaptor<T>): T = argumentCaptor.capture()
}
