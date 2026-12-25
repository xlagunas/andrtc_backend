package cat.xlagunas.andrtc.support

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.client.RestClient

/** JSON over HTTP to a server started on [port], as text. Error answers are returned, not thrown. */
class ApiClient(port: Int) {

    private val client = RestClient.builder()
        .baseUrl("http://localhost:$port")
        .defaultStatusHandler({ true }) { _, _ -> }
        .build()

    fun call(method: HttpMethod, path: String, body: String? = null, token: String? = null): ResponseEntity<String> {
        val request = client.method(method).uri(path)
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
        token?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        body?.let { request.body(it) }
        return request.retrieve().toEntity(String::class.java)
    }
}
