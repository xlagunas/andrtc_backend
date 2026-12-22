package cat.xlagunas.andrtc.token

import cat.xlagunas.andrtc.user.ExistingUserException
import cat.xlagunas.andrtc.user.User
import cat.xlagunas.andrtc.user.UserRepository
import com.google.common.collect.Lists
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.annotation.Rollback
import org.springframework.transaction.annotation.Transactional

@SpringBootTest
class TokenRepositoryImplTest {

    @Autowired
    private lateinit var tokenRepository: TokenRepository

    @Autowired
    private lateinit var userRepositoryImpl: UserRepository

    @Autowired
    internal var encoder: PasswordEncoder? = null

    internal var userId: Long = 0

    @BeforeEach
    fun setup() {
        try {
            val user = User(username = "aUsername", password = "aPassword", email = "anEmail", firstname = "aFirstName", lastname = "aLastName", modifiedDate = null, profilePic = null)
            userId = userRepositoryImpl.insertUser(user)
        } catch (e: ExistingUserException) {
            e.printStackTrace()
        }

    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingTokenException::class)
    fun addToken() {
        val token = generateFakeToken(userId, "aToken")

        tokenRepository.addToken(token.userId, token.value, token.platform)

        val tokens = tokenRepository.getUserTokens(userId)
        assertThat(tokens).hasSize(1)
        assertThat(tokens[0]).isEqualToIgnoringGivenFields(token, "id")
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingTokenException::class)
    fun getUserTokens() {
        for ((_, userId1, value, platform) in generateFakeTokenList(userId)) {
            tokenRepository.addToken(userId1, value, platform)
        }

        val tokens = tokenRepository.getUserTokens(userId)

        assertThat(tokens).hasSize(4)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingTokenException::class)
    fun removeToken() {
        for ((_, userId1, value, platform) in generateFakeTokenList(userId)) {
            tokenRepository.addToken(userId1, value, platform)
        }

        val tokens = tokenRepository.getUserTokens(userId)
        assertThat(tokens).hasSize(4)
        assertThat(tokenRepository.removeToken(userId, "aToken")).isTrue()
        assertThat(tokenRepository.getUserTokens(userId)).hasSize(3)
    }

    @Test
    @Transactional
    @Rollback
    @Throws(ExistingTokenException::class)
    fun removeTokenFromAllUsers() {
        val otherUser = userRepositoryImpl.insertUser(User(username = "other", password = "aPassword", email = "otherEmail", firstname = "aFirstName", lastname = "aLastName", modifiedDate = null, profilePic = null))
        tokenRepository.addToken(userId, "deadToken", "ANDROID")
        tokenRepository.addToken(otherUser, "deadToken", "ANDROID")
        tokenRepository.addToken(userId, "aliveToken", "ANDROID")

        tokenRepository.removeTokenFromAllUsers("deadToken")

        assertThat(tokenRepository.getUserListToken(listOf(userId, otherUser)).map { it.value }).containsExactly("aliveToken")
    }

    private fun generateFakeToken(userId: Long, value: String): Token {
        return Token(0, userId, value, "ANDROID")
    }

    private fun generateFakeTokenList(userId: Long): List<Token> {
        return Lists.newArrayList(generateFakeToken(userId, "aToken"),
                generateFakeToken(userId, "anotherToken"),
                generateFakeToken(userId, "anotherToken2"),
                generateFakeToken(userId, "anothertoken3"))
    }

}