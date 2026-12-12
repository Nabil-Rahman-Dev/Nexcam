package com.example.core.ai

import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class NexCloudJobRequest(
    val operation: String, // "auto_enhance", "pro_enhance", "denoise", "super_res", "object_remove", "bg_replace", "restore"
    val mimeType: String,
    val outputFormat: String,
    val quality: Int,
    val retentionMinutes: Int,
    val prompt: String? = null,
    val allowTraining: Boolean = false // Strictly false unless separate explicit opt-in
)

@JsonClass(generateAdapter = true)
data class NexCloudJobResponse(
    val jobId: String,
    val status: String, // "QUEUED", "PROCESSING", "COMPLETED", "FAILED", "CANCELLED"
    val uploadUrl: String? = null,
    val downloadUrl: String? = null,
    val progressPercent: Int = 0,
    val providerId: String? = null,
    val errorMessage: String? = null
)

/**
 * Provider-independent REST contract for optional self-hosted NexCloud GPU backends.
 * Production deployment requires configuring NEXCLOUD_BASE_URL and server-side provider secrets.
 * Local camera & Firebase AI Logic features do not require this custom server.
 */
interface NexCloudRestApi {
    @POST("v1/jobs")
    suspend fun createJob(
        @Header("Authorization") bearerToken: String,
        @Body request: NexCloudJobRequest
    ): NexCloudJobResponse

    @GET("v1/jobs/{jobId}")
    suspend fun getJobStatus(
        @Header("Authorization") bearerToken: String,
        @Path("jobId") jobId: String
    ): NexCloudJobResponse

    @POST("v1/jobs/{jobId}/cancel")
    suspend fun cancelJob(
        @Header("Authorization") bearerToken: String,
        @Path("jobId") jobId: String
    ): NexCloudJobResponse

    @DELETE("v1/jobs/{jobId}")
    suspend fun deleteJobAndAssets(
        @Header("Authorization") bearerToken: String,
        @Path("jobId") jobId: String
    )
}
