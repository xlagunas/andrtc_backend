package cat.xlagunas.andrtc.token

interface TokenService {

    @Throws(ExistingTokenException::class)
    fun addToken(token: Token)

    fun removeToke(token: Token)

    /** For a token that no longer reaches any device, whoever registered it. */
    fun removeUnregisteredToken(value: String)

    fun getUsersToken(userId: Long): List<String>

    fun getUsersToken(userIdList: List<Long>): List<String>
}
