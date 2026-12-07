package cat.xlagunas.andrtc.push

import cat.xlagunas.andrtc.common.MessageType
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.io.StringWriter

class PushMessageDataTest {

    private lateinit var mapper: ObjectMapper

    @BeforeEach
    fun setUp() {
        mapper = ObjectMapper()
        mapper.enable(SerializationFeature.INDENT_OUTPUT)
    }

    @Test
    fun whenCreatedThroughBuilder_thenObjectHasRightValues() {
        val message = getTestMessage()

        assertThat(message.eventType).isEqualTo(MessageType.ACCEPT_CALL)
        assertThat(message.params).hasSize(2)
        assertThat(message.params).containsEntry("firstParam", 15)
        assertThat(message.params).containsEntry("secondParam", "anotherValue")
    }

    @Test
    @Throws(IOException::class)
    fun whenSerialized_thenAllPropertiesFound() {
        val writer = StringWriter()
        val testMessage = getTestMessage()
        mapper.writeValue(writer, testMessage)

        println(writer.toString())

        val message = mapper.readValue(writer.toString(), PushMessageData::class.java)
        assertThat(message).isEqualToComparingFieldByField(testMessage)
    }

    private fun getTestMessage(): PushMessageData =
        PushMessageData(
            MessageType.ACCEPT_CALL,
            mapOf(
                "firstParam" to 15,
                "secondParam" to "anotherValue"
            )
        )
}
