package cat.xlagunas.andrtc.push

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.CompletableFuture

interface PushNotificationRepository {
    @POST("v1/projects/{projectId}/messages:send")
    fun sendPush(@Path("projectId") projectId: String, @Body message: RequestBody): CompletableFuture<ResponseBody>
}
