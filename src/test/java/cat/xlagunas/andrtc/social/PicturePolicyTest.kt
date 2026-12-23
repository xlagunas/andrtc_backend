package cat.xlagunas.andrtc.social

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PicturePolicyTest {

    private val prefix = "https://lh3.googleusercontent.com/"

    @Test
    fun `pictures served by Google over https are accepted`() {
        listOf(
            "https://lh3.googleusercontent.com/a/x",
            "https://googleusercontent.com/x",
            prefix + "a".repeat(1024 - prefix.length)
        ).forEach { assertThat(PicturePolicy.accepted(it)).isEqualTo(it) }
    }

    @Test
    fun `any other picture is ignored`() {
        listOf(
            null,
            "",
            "  ",
            "http://lh3.googleusercontent.com/x",
            "https://evilgoogleusercontent.com/x",
            "https://googleusercontent.com.evil.com/x",
            "https://googleusercontent.com@evil.com/x",
            "not a url",
            prefix + "a".repeat(1025 - prefix.length)
        ).forEach { assertThat(PicturePolicy.accepted(it)).describedAs(it).isNull() }
    }

    @Test
    fun `an empty, Google or placeholder picture may be replaced`() {
        listOf(
            null,
            "",
            "https://lh3.googleusercontent.com/a/x",
            "STRING_REFERENCE_FOR_DEFAULT_IMAGE_IN_USER_CONVERTER"
        ).forEach { assertThat(PicturePolicy.mayReplace(it)).describedAs(it).isTrue() }
    }

    @Test
    fun `a picture that the user set is kept`() {
        listOf("https://example.com/me.png", "https://example.com/my photo.png")
            .forEach { assertThat(PicturePolicy.mayReplace(it)).describedAs(it).isFalse() }
    }
}
