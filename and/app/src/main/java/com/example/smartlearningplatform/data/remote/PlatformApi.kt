package com.example.learningplatform.data.remote

import com.example.learningplatform.data.model.ApiResponse
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.*

data class DiscussionPostRequest(
    val body: String,
    val parentId: Long? = null
)

interface PlatformApi {
    @POST("api/auth/{action}")
    suspend fun authenticate(@Path("action") action: String, @Body credentials: Map<String, String>): ApiResponse<JsonObject>

    @GET("api/enrollments")
    suspend fun enrollments(@Header("Authorization") auth: String): ApiResponse<JsonArray>

    @POST("api/courses/{id}/enroll")
    suspend fun enroll(@Header("Authorization") auth: String, @Path("id") id: Long, @Body input: Map<String, String>): ApiResponse<JsonObject>

    @GET("api/courses/{id}/materials")
    suspend fun materials(@Header("Authorization") auth: String, @Path("id") id: Long): ApiResponse<JsonArray>

    @Streaming
    @GET("api/materials/{id}/file")
    suspend fun download(@Header("Authorization") auth: String, @Path("id") id: Long): ResponseBody

    @GET("api/admin/students")
    suspend fun students(@Header("Authorization") auth: String): ApiResponse<JsonObject>

    @Multipart
    @POST("api/admin/upload-video")
    suspend fun uploadVideo(
        @Header("Authorization") auth: String,
        @Part("course_id") courseId: RequestBody,
        @Part("module_id") moduleId: RequestBody,
        @Part("module_name") moduleName: RequestBody,
        @Part("title") title: RequestBody,
        @Part file: MultipartBody.Part
    ): ApiResponse<Any>

    @Multipart
    @POST("api/admin/materials")
    suspend fun uploadMaterial(
        @Header("Authorization") auth: String,
        @Part("course_id") courseId: RequestBody,
        @Part("title") title: RequestBody,
        @Part file: MultipartBody.Part
    ): ApiResponse<Any>

    @PATCH("api/admin/lessons/{id}")
    suspend fun rename(@Header("Authorization") auth: String, @Path("id") id: Long, @Body input: Map<String, String>): ApiResponse<Boolean>

    @DELETE("api/admin/courses/{id}")
    suspend fun removeCourse(@Header("Authorization") auth: String, @Path("id") id: Long): ApiResponse<Boolean>

    @DELETE("api/admin/lessons/{id}/video")
    suspend fun remove(@Header("Authorization") auth: String, @Path("id") id: Long): ApiResponse<Boolean>

    @GET("api/courses/{id}/modules/{module}/discussion")
    suspend fun discussion(
        @Header("Authorization") auth: String,
        @Path("id") id: Long,
        @Path("module") module: Int
    ): ApiResponse<JsonArray>

    @POST("api/courses/{id}/modules/{module}/discussion")
    suspend fun post(
        @Header("Authorization") auth: String,
        @Path("id") id: Long,
        @Path("module") module: Int,
        @Body input: DiscussionPostRequest
    ): ApiResponse<Boolean>
}