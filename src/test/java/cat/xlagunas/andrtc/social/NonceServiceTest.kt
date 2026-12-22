package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.authentication.JwtTokenUtil
import cat.xlagunas.andrtc.user.UserDto
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class NonceServiceTest {

    private val clock = MovableClock(Instant.parse("2026-12-22T10:00:00Z"))
    private val service = NonceService(SECRET, clock)

    @Test
    fun `an issued nonce is usable until it is consumed`() {
        val nonce = service.issue()

        assertThat(service.isUsable(nonce)).isTrue()
        assertThat(service.isUsable(nonce)).isTrue()
        assertThat(service.consume(nonce)).isTrue()
        assertThat(service.isUsable(nonce)).isFalse()
        assertThat(service.consume(nonce)).isFalse()
    }

    @Test
    fun `a nonce expires after 30 minutes`() {
        val nonce = service.issue()

        clock.advance(Duration.ofMinutes(30).minusSeconds(1))
        assertThat(service.isUsable(nonce)).isTrue()

        clock.advance(Duration.ofSeconds(1))
        assertThat(service.isUsable(nonce)).isFalse()
        assertThat(service.consume(nonce)).isFalse()
    }

    @Test
    fun `an altered nonce is refused`() {
        val nonce = service.issue()
        val bytes = Base64.getUrlDecoder().decode(nonce)

        bytes.indices.forEach { position ->
            val altered = bytes.copyOf().also { it[position] = (it[position] + 1).toByte() }
            val text = Base64.getUrlEncoder().withoutPadding().encodeToString(altered)

            assertThat(service.isUsable(text)).describedAs("byte $position").isFalse()
            assertThat(service.consume(text)).describedAs("byte $position").isFalse()
        }
        // The last character of this length carries unused bits: another spelling of the same bytes.
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val respelled = nonce.dropLast(1) + alphabet[alphabet.indexOf(nonce.last()) + 1]
        assertThat(Base64.getUrlDecoder().decode(respelled)).isEqualTo(bytes)

        val jwt = JwtTokenUtil().let {
            ReflectionTestUtils.setField(it, "secret", SECRET)
            ReflectionTestUtils.setField(it, "expiration", 3600L)
            it.generateToken(UserDto(username = "anna"))
        }
        listOf(respelled, "$nonce=", "", "x", "not base64 !", jwt).forEach {
            assertThat(service.isUsable(it)).describedAs(it).isFalse()
            assertThat(service.consume(it)).describedAs(it).isFalse()
        }
    }

    @Test
    fun `a nonce from another secret is refused`() {
        val other = NonceService(Base64.getEncoder().encodeToString(ByteArray(64) { 2 }), clock)

        assertThat(service.isUsable(other.issue())).isFalse()
        assertThat(service.consume(other.issue())).isFalse()
    }

    @Test
    fun `only one of many simultaneous callers consumes it`() {
        val pool = Executors.newFixedThreadPool(32)
        try {
            repeat(20) {
                val nonce = service.issue()
                val start = CountDownLatch(1)
                val results = (1..32).map { pool.submit<Boolean> { start.await(); service.consume(nonce) } }
                start.countDown()

                assertThat(results.count { it.get(10, TimeUnit.SECONDS) }).isEqualTo(1)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `spent nonces are forgotten once they expire`() {
        repeat(100) { service.consume(service.issue()) }
        assertThat(service.spentCount).isEqualTo(100)

        clock.advance(Duration.ofMinutes(31))
        service.consume(service.issue())

        assertThat(service.spentCount).isEqualTo(1)
    }

    private class MovableClock(private var now: Instant) : Clock() {
        fun advance(time: Duration) {
            now = now.plus(time)
        }

        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }

    private companion object {
        val SECRET: String = Base64.getEncoder().encodeToString(ByteArray(64) { 1 })
    }
}
