package cat.xlagunas.andrtc.call

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class IceServerServiceTest {

    // 24 hours before 1798200000.
    private val clock = Clock.fixed(Instant.ofEpochSecond(1798113600), ZoneOffset.UTC)

    @Test
    fun `the turn credential is the one coturn works out from the same secret`() {
        val servers = IceServerService("turn.test", "test-turn-secret", clock).iceServersFor(42)

        assertEquals(
            listOf(
                IceServerDto(listOf("stun:turn.test:3478")),
                IceServerDto(
                    listOf("turn:turn.test:3478?transport=udp", "turn:turn.test:3478?transport=tcp"),
                    "1798200000:42",
                    // printf '1798200000:42' | openssl dgst -sha1 -hmac 'test-turn-secret' -binary | base64
                    "o8dtNFn9Kxzh9TykYXpW1+tgw3Y="
                )
            ),
            servers
        )
    }

    @Test
    fun `without a secret or a host there are no servers`() {
        assertEquals(emptyList<IceServerDto>(), IceServerService("turn.test", "", clock).iceServersFor(42))
        assertEquals(emptyList<IceServerDto>(), IceServerService("", "test-turn-secret", clock).iceServersFor(42))
    }
}
