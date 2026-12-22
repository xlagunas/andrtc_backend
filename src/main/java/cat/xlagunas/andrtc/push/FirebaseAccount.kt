package cat.xlagunas.andrtc.push

import com.google.auth.oauth2.ServiceAccountCredentials
import org.slf4j.LoggerFactory
import java.io.File

/** The Firebase service account used to send pushes. */
class FirebaseAccount(val projectId: String, private val credentials: ServiceAccountCredentials) {

    /** A valid OAuth access token, fetched or renewed when needed. Blocks while doing so. */
    fun accessToken(): String {
        credentials.refreshIfExpired()
        return checkNotNull(credentials.accessToken).tokenValue
    }

    companion object {
        private const val SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
        private val log = LoggerFactory.getLogger(FirebaseAccount::class.java)

        /** Null, with a warning, when [path] does not lead to a usable service account key. */
        fun load(path: String): FirebaseAccount? {
            val file = File(path)
            if (path.isBlank() || !file.isFile) {
                log.warn("Push notifications are off: no Firebase service account file")
                return null
            }
            return try {
                val credentials = file.inputStream().use { ServiceAccountCredentials.fromStream(it) }
                val projectId = requireNotNull(credentials.projectId)
                FirebaseAccount(projectId, credentials.createScoped(listOf(SCOPE)) as ServiceAccountCredentials)
            } catch (e: Exception) {
                // Only the exception type: parser messages can quote the file, which holds a private key
                log.error("Push notifications are off: cannot load {} ({})", path, e.javaClass.simpleName)
                null
            }
        }
    }
}
