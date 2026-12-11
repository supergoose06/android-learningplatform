package com.example.learningplatform.data.remote

import com.example.learningplatform.data.model.ApiResponse
import com.example.learningplatform.data.model.CourseDto
import com.example.learningplatform.data.model.LessonDto
import com.example.learningplatform.data.model.ProgressRequest
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import com.google.gson.JsonArray
interface ApiService {
    @GET("api/courses")
    suspend fun getCourses(): ApiResponse<List<CourseDto>>

    @GET("api/courses/{courseId}/lessons")
    suspend fun getLessons(@Header("Authorization") auth: String, @Path("courseId") courseId: Long): ApiResponse<List<LessonDto>>

    @GET("api/courses/top-subscribed")
    suspend fun getTopSubscribed(): ApiResponse<JsonArray>

    @POST("api/progress")
    suspend fun reportProgress(@Header("Authorization") auth: String, @Body req: ProgressRequest): ApiResponse<Any>
}

object NetworkClient {
    // 模拟器访问电脑本机用 10.0.2.2；若真机测试，改成电脑的局域网 IP（如 http://192.168.1.10:8000/）
    const val BASE_URL = "http://127.0.0.1:8001/"

    val api: ApiService by lazy { retrofit.create(ApiService::class.java) }
    val platform: PlatformApi by lazy { retrofit.create(PlatformApi::class.java) }
    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    }
}
