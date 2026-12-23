package cat.xlagunas.andrtc.social

import cat.xlagunas.andrtc.user.UserRepository
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import java.util.Random

/** Proposes a username that is free right now. It is not reserved. */
class UsernameProposer(
    private val userRepository: UserRepository,
    private val random: Random = SecureRandom()
) {

    /** [preferred] is an email address or a username. Null means that the user has to type one. */
    fun propose(preferred: String?, firstName: String?, lastName: String?): String? {
        val base = listOf(
            clean(preferred.orEmpty().substringBefore('@').substringBefore('+')),
            clean(firstName.orEmpty() + lastName.orEmpty())
        ).firstOrNull { it.length >= MIN_LENGTH } ?: FALLBACK

        // Random rather than consecutive numbers, so as not to reveal how many people share a name.
        val candidates = sequence {
            yield(base)
            repeat(TRIES) { yield(base + between(100, 999)) }
            repeat(TRIES) { yield(base + between(100_000, 999_999)) }
        }
        // One at a time, so that the unique index's own rules decide what is taken (case, accents).
        return candidates.firstOrNull { !userRepository.usernameExists(it) }
    }

    private fun clean(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' }
            .take(MAX_LENGTH)

    private fun between(from: Int, to: Int) = from + random.nextInt(to - from + 1)

    private companion object {
        const val MIN_LENGTH = 3
        const val MAX_LENGTH = 30
        const val TRIES = 3
        const val FALLBACK = "user"
        val MARKS = Regex("\\p{M}")
    }
}
