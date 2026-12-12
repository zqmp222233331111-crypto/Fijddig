package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.io.File
import java.util.concurrent.TimeUnit

private const val REPLICATE_BASE_URL = "https://api.replicate.com/"
private const val DEMUCS_VERSION = "25a173108cff36ef9f80f854c162d01df9e6528be175794b81158fa03836d953"

@JsonClass(generateAdapter = true)
data class ReplicateFileUrls(
    val get: String
)

@JsonClass(generateAdapter = true)
data class ReplicateFileResponse(
    val id: String,
    val urls: ReplicateFileUrls
)

@JsonClass(generateAdapter = true)
data class DemucsInput(
    val audio: String,
    @Json(name = "model_name") val modelName: String = "htdemucs",
    val stem: String = "vocals",
    @Json(name = "output_format") val outputFormat: String = "mp3"
)

@JsonClass(generateAdapter = true)
data class CreatePredictionRequest(
    val version: String = DEMUCS_VERSION,
    val input: DemucsInput
)

@JsonClass(generateAdapter = true)
data class PredictionResponse(
    val id: String,
    val status: String,
    val output: Map<String, String?>? = null,
    val error: String? = null
)

interface ReplicateRetrofitApi {
    @Multipart
    @POST("v1/files")
    suspend fun uploadFile(
        @Header("Authorization") authHeader: String,
        @Part content: MultipartBody.Part
    ): Response<ReplicateFileResponse>

    @POST("v1/predictions")
    suspend fun createPrediction(
        @Header("Authorization") authHeader: String,
        @Body request: CreatePredictionRequest
    ): Response<PredictionResponse>

    @GET("v1/predictions/{id}")
    suspend fun getPrediction(
        @Header("Authorization") authHeader: String,
        @Path("id") id: String
    ): Response<PredictionResponse>
}

class ReplicateVocalService {

    private val okHttpClient: OkHttpClient by lazy {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .addInterceptor(logger)
            .build()
    }

    private val api: ReplicateRetrofitApi by lazy {
        Retrofit.Builder()
            .baseUrl(REPLICATE_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ReplicateRetrofitApi::class.java)
    }

    suspend fun isolatePureVocals(
        apiToken: String,
        inputAudioFile: File,
        outputVocalsFile: File,
        onStageProgress: (stage: String, progressPercent: Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val cleanToken = apiToken.trim()
        if (cleanToken.isBlank()) {
            throw IllegalStateException("Replicate API Token পাওয়া যায়নি। অনুগ্রহ করে সেটিংসে গিয়ে Token দিন।")
        }
        val authHeader = "Bearer $cleanToken"

        onStageProgress("অডিও সার্ভারে আপলোড হচ্ছে...", 25)
        val requestBody = inputAudioFile.asRequestBody("audio/mp4".toMediaType())
        val part = MultipartBody.Part.createFormData("content", inputAudioFile.name, requestBody)
        val uploadResp = api.uploadFile(authHeader, part)
        if (!uploadResp.isSuccessful) {
            throw mapHttpError(uploadResp.code(), uploadResp.errorBody()?.string())
        }
        val uploadedUrl = uploadResp.body()?.urls?.get
            ?: throw IllegalStateException("সার্ভার থেকে আপলোড লিংক পাওয়া যায়নি।")

        onStageProgress("AI দিয়ে সব ব্যাকগ্রাউন্ড মিউজিক ও নয়েজ রিমুভ হচ্ছে...", 45)
        val predResp = api.createPrediction(
            authHeader = authHeader,
            request = CreatePredictionRequest(
                input = DemucsInput(audio = uploadedUrl)
            )
        )
        if (!predResp.isSuccessful) {
            throw mapHttpError(predResp.code(), predResp.errorBody()?.string())
        }
        var prediction = predResp.body()
            ?: throw IllegalStateException("Prediction শুরু করা যায়নি।")

        var pollAttempts = 0
        while (prediction.status == "starting" || prediction.status == "processing") {
            delay(2_200L)
            pollAttempts++
            val progressEstimate = (45 + (pollAttempts * 3).coerceAtMost(35))
            onStageProgress("ভয়েস আলাদা করা হচ্ছে (${prediction.status})...", progressEstimate)

            val statusResp = api.getPrediction(authHeader, prediction.id)
            if (!statusResp.isSuccessful) {
                throw mapHttpError(statusResp.code(), statusResp.errorBody()?.string())
            }
            prediction = statusResp.body()
                ?: throw IllegalStateException("Prediction স্ট্যাটাস পড়া যায়নি।")
        }

        if (prediction.status != "succeeded") {
            throw IllegalStateException(
                prediction.error ?: "ব্যাকগ্রাউন্ড সাউন্ড রিমুভ করতে ব্যর্থ হয়েছে (${prediction.status})।"
            )
        }

        val vocalsUrl = prediction.output?.get("vocals")
            ?: prediction.output?.values?.firstOrNull { !it.isNullOrBlank() }
            ?: throw IllegalStateException("AI থেকে পরিষ্কার ভয়েস আউটপুট লিংক পাওয়া যায়নি।")

        onStageProgress("পরিষ্কার ভয়েস ডাউনলোড হচ্ছে...", 84)
        downloadBinaryFile(vocalsUrl, outputVocalsFile)
        outputVocalsFile
    }

    suspend fun downloadDirectVideo(
        url: String,
        targetFile: File,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("ভিডিও লিংক ডাউনলোড ব্যর্থ হয়েছে (HTTP ${response.code})।")
            }
            val body = response.body ?: throw IllegalStateException("খালি রেসপন্স পাওয়া গেছে।")
            val contentType = body.contentType()?.toString().orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) {
                throw IllegalStateException(
                    "এটি সরাসরি ভিডিও ফাইল (.mp4) লিংক নয়—একটি ওয়েবপেজ লিংক। গ্যালারি থেকে ভিডিও বাছুন বা সরাসরি .mp4 লিংক দিন।"
                )
            }
            val totalBytes = body.contentLength()
            var copiedBytes = 0L
            body.byteStream().use { input ->
                targetFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                        if (totalBytes > 0) {
                            onProgress(((copiedBytes * 100) / totalBytes).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
        }
        targetFile
    }

    private fun downloadBinaryFile(url: String, targetFile: File) {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("ভয়েস ফাইল ডাউনলোড ব্যর্থ হয়েছে (HTTP ${response.code})।")
            }
            val body = response.body ?: throw IllegalStateException("ভয়েস ফাইল খালি।")
            body.byteStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    private fun mapHttpError(code: Int, rawBody: String?): IllegalStateException {
        return when (code) {
            401, 403 -> IllegalStateException("আপনার Replicate API Token সঠিক নয় বা মেয়াদ শেষ হয়েছে। সেটিংস থেকে সঠিক Token দিন।")
            402 -> IllegalStateException("আপনার Replicate অ্যাকাউন্টের ফ্রি ক্রেডিট শেষ হয়ে গেছে। Replicate ড্যাশবোর্ডে বিলিং চেক করুন।")
            429 -> IllegalStateException("অতিরিক্ত রিকোয়েস্ট পাঠানো হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন।")
            else -> IllegalStateException("API ত্রুটি (HTTP $code): ${rawBody?.take(140).orEmpty()}")
        }
    }
}
