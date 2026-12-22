package cat.xlagunas.andrtc.token

import com.google.common.collect.Lists

class TokenServiceImpl(private val tokenRepository: TokenRepository) : TokenService {

    @Throws(ExistingTokenException::class)
    override fun addToken(token: Token) {
        tokenRepository.addToken(token.userId, token.value, token.platform)
    }

    override fun removeToke(token: Token) {
        tokenRepository.removeToken(token.userId, token.value)
    }

    override fun removeUnregisteredToken(value: String) {
        tokenRepository.removeTokenFromAllUsers(value)
    }

    override fun getUsersToken(userId: Long): List<String> {
        return Lists.transform(tokenRepository.getUserTokens(userId)) { token -> token!!.value }
    }

    override fun getUsersToken(userIdList: List<Long>): List<String> {
        if (userIdList.isEmpty()) return emptyList()
        return tokenRepository.getUserListToken(userIdList.distinct()).map { it.value }
    }
}
