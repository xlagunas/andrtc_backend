package cat.xlagunas.andrtc.user

import java.util.Optional

interface UserRepository {

    @Throws(ExistingUserException::class)
    fun insertUser(user: User): Long

    @Throws(UserNotFoundException::class)
    fun findUser(userId: Long): User

    @Throws(UserNotFoundException::class)
    fun findUser(username: String): User

    fun findUserOptional(userId: Long): Optional<User>

    fun findUsers(username: String): List<User>

    /** Compared as the unique index does: case and accents do not count. */
    fun usernameExists(username: String): Boolean

    fun emailExists(email: String): Boolean

    fun updatePassword(userId: Long, password: String): Boolean

    /** From now on the user may have no password. */
    fun enableSocialLogin(userId: Long)

    fun updateProfilePic(userId: Long, thumbnail: String): Boolean
}
