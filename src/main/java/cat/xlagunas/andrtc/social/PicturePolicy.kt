package cat.xlagunas.andrtc.social

import java.net.URI
import java.net.URISyntaxException

/** Only pictures hosted by Google are taken from a token, and a picture the user chose is never replaced. */
object PicturePolicy {

    private const val HOST = "googleusercontent.com"
    private const val MAX_LENGTH = 1024

    /** The URL, or null when it must be ignored. */
    fun accepted(url: String?): String? {
        if (url == null || url.length > MAX_LENGTH) return null
        val uri = try {
            URI(url)
        } catch (e: URISyntaxException) {
            return null
        }
        val host = uri.host?.lowercase() ?: return null
        val fromGoogle = host == HOST || host.endsWith(".$HOST")
        return url.takeIf { uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null && fromGoogle }
    }

    fun mayReplace(stored: String?): Boolean =
        stored == null || !isWebUrl(stored) || accepted(stored) != null

    // By prefix: a URL that java.net.URI cannot parse (a space, say) is still one that the user set.
    private fun isWebUrl(text: String) =
        text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)
}
