package cat.xlagunas.andrtc.token

import org.assertj.core.api.AssertionsForInterfaceTypes.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import java.util.*

class TokenServiceImplTest {
    @Mock
    private lateinit var tokenRepository: TokenRepository
    private lateinit var tokenService: TokenService

    @BeforeEach
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        tokenService = TokenServiceImpl(tokenRepository)
    }

    @Test
    @Throws(ExistingTokenException::class)
    fun whenAddingNewToken_thenNewTokenValid() {
        tokenService.addToken(token)

        verify<TokenRepository>(tokenRepository).addToken(USER_ID.toLong(), VALUE, PLATFORM)
    }

    @Test
    @Throws(Exception::class)
    fun whenRemovingNewToken_thenDeleted() {
        tokenService.removeToke(token)

        verify<TokenRepository>(tokenRepository).removeToken(USER_ID.toLong(), VALUE)
    }

    @Test
    fun removingAnUnregisteredToken_deletesItWhoeverOwnsIt() {
        tokenService.removeUnregisteredToken(VALUE)

        verify(tokenRepository).removeTokenFromAllUsers(VALUE)
    }

    @Test
    @Throws(Exception::class)
    fun getUserToken() {
        `when`(tokenRepository.getUserTokens(USER_ID.toLong())).thenReturn(Arrays.asList(token))

        val tokenList = tokenService.getUsersToken(USER_ID.toLong())

        assertThat(tokenList[0]).contains(VALUE)
    }

    @Test
    fun getTokensForSeveralUsers_usesSingleRepositoryQuery() {
        `when`(tokenRepository.getUserListToken(listOf(1L, 2L))).thenReturn(listOf(token))

        assertThat(tokenService.getUsersToken(listOf(1L, 2L, 2L))).containsExactly(VALUE)
        verify(tokenRepository).getUserListToken(listOf(1L, 2L))
    }

    @Test
    fun getTokensForEmptyList_doesNotHitRepository() {
        assertThat(tokenService.getUsersToken(emptyList<Long>())).isEmpty()
        org.mockito.Mockito.verifyNoInteractions(tokenRepository)
    }

    companion object {

        private val USER_ID = 10
        private val VALUE = "ASDFG1234512"
        private val PLATFORM = "ANDROID"

        private val token: Token
            get() = Token(0, USER_ID.toLong(), VALUE, PLATFORM)
    }

}