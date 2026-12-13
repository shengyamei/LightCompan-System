package org.csu.lightcompanion.app.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

class BizError(val code: Int, override val message: String) : Exception(message)

interface LightCompanApi {

    // 账号
    @POST("auth/login")
    suspend fun login(@Body req: LoginRequest): ApiResponse<LoginResult>

    @POST("auth/register")
    suspend fun register(@Body req: RegisterRequest): ApiResponse<LoginResult>

    @GET("user/me")
    suspend fun me(): ApiResponse<MeResult>

    // 资料 / 隐私
    @GET("user/profile")
    suspend fun profile(): ApiResponse<UserProfile>

    @PUT("user/profile")
    suspend fun updateProfile(@Body req: ProfileUpdate): ApiResponse<UserProfile>

    @GET("user/export")
    suspend fun export(): ApiResponse<Map<String, Any?>>?

    @DELETE("user/account")
    suspend fun deleteAccount(): ApiResponse<Any?>?

    // 数据源授权
    @GET("datasources")
    suspend fun dataSources(): ApiResponse<List<DataSourceAuth>>

    @POST("datasources")
    suspend fun addDataSource(@Body req: DataSourceRequest): ApiResponse<DataSourceAuth>

    @PUT("datasources/{id}")
    suspend fun updateDataSource(@Path("id") id: Long, @Body req: DataSourceRequest): ApiResponse<DataSourceAuth>

    // 状态分
    @GET("score/today")
    suspend fun scoreToday(): ApiResponse<TodayStatus>

    @GET("score/week")
    suspend fun scoreWeek(@Query("end") end: String? = null): ApiResponse<List<StateScore>>

    // 建议
    @GET("suggestions")
    suspend fun suggestions(@Query("excludeIds") excludeIds: String? = null): ApiResponse<List<SuggestionView>>

    @POST("suggestions/{id}/action")
    suspend fun suggestionAction(@Path("id") id: Long, @Body req: ActionRequest): ApiResponse<Any?>?

    @POST("suggestions/{id}/complete")
    suspend fun suggestionComplete(@Path("id") id: Long, @Body req: CompleteRequest): ApiResponse<Any?>?

    // 状态记录
    @POST("checkin")
    suspend fun createCheckin(@Body req: CheckinRequest): ApiResponse<StateCheckin>

    @GET("checkin")
    suspend fun checkins(): ApiResponse<List<StateCheckin>>

    @POST("checkin/activity")
    suspend fun createActivity(@Body req: ActivityRequest): ApiResponse<ActivityLog>

    @DELETE("checkin/{id}")
    suspend fun deleteCheckin(@Path("id") id: Long): ApiResponse<Any?>?

    @DELETE("checkin/activity/{id}")
    suspend fun deleteActivity(@Path("id") id: Long): ApiResponse<Any?>?

    // 计划
    @GET("plans")
    suspend fun plans(): ApiResponse<List<PlanReminder>>

    @GET("plans/due")
    suspend fun plansDue(): ApiResponse<List<PlanReminder>>

    @POST("plans")
    suspend fun createPlan(@Body req: PlanRequest): ApiResponse<PlanReminder>

    @PUT("plans/{id}")
    suspend fun updatePlan(@Path("id") id: Long, @Body req: PlanRequest): ApiResponse<PlanReminder>

    @POST("plans/{id}/done")
    suspend fun planDone(@Path("id") id: Long): ApiResponse<PlanReminder>

    @DELETE("plans/{id}")
    suspend fun deletePlan(@Path("id") id: Long): ApiResponse<Any?>?

    // 设备数据
    @POST("device/import")
    suspend fun importDevice(@Body req: DeviceImportRequest): ApiResponse<Int>

    @GET("device/data")
    suspend fun deviceData(@Query("metric") metric: String? = null): ApiResponse<List<DeviceData>>

    // 时间线
    @GET("timeline")
    suspend fun timelineDay(@Query("date") date: String? = null): ApiResponse<DayTimeline>

    @GET("timeline/week")
    suspend fun timelineWeek(@Query("end") end: String? = null): ApiResponse<WeekData>

    // 兴趣
    @GET("interests/topics")
    suspend fun topics(): ApiResponse<List<Topic>>

    @POST("interests/chat")
    suspend fun chat(@Body req: ChatRequest): ApiResponse<ChatResult>

    @GET("interests/tries")
    suspend fun tries(): ApiResponse<List<InterestTry>>

    @POST("interests/tries")
    suspend fun createTry(@Body req: TryRequest): ApiResponse<InterestTry>

    @POST("interests/tries/{id}/complete")
    suspend fun completeTry(@Path("id") id: Long, @Body req: CompleteTryRequest): ApiResponse<InterestTry>

    @GET("interests/review")
    suspend fun review(): ApiResponse<List<ReviewItem>>

    // 安全与知识
    @POST("safety/check")
    suspend fun safetyCheck(@Body req: SafetyRequest): ApiResponse<SafetyResult>

    @GET("safety/rules")
    suspend fun safetyRules(): ApiResponse<List<SafetyRule>>

    @GET("knowledge")
    suspend fun knowledge(@Query("keyword") keyword: String? = null): ApiResponse<List<KnowledgeItem>>

    // 偏好
    @GET("preferences")
    suspend fun preferences(): ApiResponse<PreferencesView>

    @POST("preferences/close-tag")
    suspend fun closeTag(@Body req: TagRequest): ApiResponse<Any?>?

    @POST("preferences/reopen-tag")
    suspend fun reopenTag(@Body req: TagRequest): ApiResponse<Any?>?

    // 运维
    @GET("admin/health")
    suspend fun health(): ApiResponse<Map<String, Any?>>

    @POST("admin/offline")
    suspend fun adminOffline(@Query("enabled") enabled: Boolean): ApiResponse<Any?>

    @POST("admin/jobs/score-all")
    suspend fun adminScoreAll(): ApiResponse<Any?>

    @POST("admin/demo/reset")
    suspend fun adminResetDemo(): ApiResponse<Any?>

    @DELETE("device/demo")
    suspend fun clearDemoDevice(): ApiResponse<Any?>
}

object ApiClient {

    private val gson: Gson = GsonBuilder().create()

    @Volatile
    var token: String? = null

    @Volatile
    private var base: String = Store.DEFAULT_BASE

    @Volatile
    private var retrofit: Retrofit = build(base)

    var baseUrl: String
        get() = base
        set(value) {
            base = Store.normalize(value)
            retrofit = build(base)
        }

    private fun build(url: String): Retrofit = Retrofit.Builder()
        .baseUrl(url)
        .client(
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                    token?.let { request.header("Authorization", "Bearer $it") }
                    chain.proceed(request.build())
                }
                .build()
        )
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    val api: LightCompanApi
        get() = retrofit.create(LightCompanApi::class.java)
}

/** 仓库层：统一解包 ApiResponse，code != 0 抛 BizError */
object Repo {

    private suspend fun <T> call(block: suspend () -> ApiResponse<T>): T {
        val resp: ApiResponse<T> = try {
            block()
        } catch (e: HttpException) {
            throw BizError(e.code(), "HTTP ${e.code()}")
        }
        if (resp.code != 0) throw BizError(resp.code, resp.message)
        @Suppress("UNCHECKED_CAST")
        return (resp.data ?: Unit) as T
    }

    private suspend fun run(block: suspend () -> ApiResponse<Any?>?): Unit {
        val resp = try {
            block()
        } catch (e: HttpException) {
            throw BizError(e.code(), "HTTP ${e.code()}")
        } ?: return
        if (resp.code != 0) throw BizError(resp.code, resp.message)
    }

    suspend fun login(account: String, password: String): LoginResult =
        call { ApiClient.api.login(LoginRequest(account, password)) }

    suspend fun register(account: String, password: String, nickname: String?): LoginResult =
        call { ApiClient.api.register(RegisterRequest(account, password, nickname)) }

    suspend fun me(): MeResult = call { ApiClient.api.me() }

    suspend fun profile(): UserProfile = call { ApiClient.api.profile() }

    suspend fun updateProfile(req: ProfileUpdate): UserProfile = call { ApiClient.api.updateProfile(req) }

    suspend fun exportData(): Map<String, Any?>? {
        val resp = ApiClient.api.export() ?: return null
        if (resp.code != 0) throw BizError(resp.code, resp.message)
        return resp.data
    }

    suspend fun deleteAccount() = run { ApiClient.api.deleteAccount() }

    suspend fun dataSources(): List<DataSourceAuth> = call { ApiClient.api.dataSources() }

    suspend fun addDataSource(req: DataSourceRequest): DataSourceAuth = call { ApiClient.api.addDataSource(req) }

    suspend fun updateDataSource(id: Long, req: DataSourceRequest): DataSourceAuth =
        call { ApiClient.api.updateDataSource(id, req) }

    suspend fun scoreToday(): TodayStatus = call { ApiClient.api.scoreToday() }

    suspend fun suggestions(excludeIds: String? = null): List<SuggestionView> =
        call { ApiClient.api.suggestions(excludeIds) }

    suspend fun suggestionAction(id: Long, action: String) = run { ApiClient.api.suggestionAction(id, ActionRequest(action)) }

    suspend fun suggestionComplete(id: Long, feedback: Int) =
        run { ApiClient.api.suggestionComplete(id, CompleteRequest(feedback)) }

    suspend fun createCheckin(req: CheckinRequest): StateCheckin = call { ApiClient.api.createCheckin(req) }

    suspend fun checkins(): List<StateCheckin> = call { ApiClient.api.checkins() }

    suspend fun createActivity(req: ActivityRequest): ActivityLog = call { ApiClient.api.createActivity(req) }

    suspend fun deleteCheckin(id: Long) = run { ApiClient.api.deleteCheckin(id) }

    suspend fun deleteActivity(id: Long) = run { ApiClient.api.deleteActivity(id) }

    suspend fun plans(): List<PlanReminder> = call { ApiClient.api.plans() }

    suspend fun plansDue(): List<PlanReminder> = call { ApiClient.api.plansDue() }

    suspend fun createPlan(req: PlanRequest): PlanReminder = call { ApiClient.api.createPlan(req) }

    suspend fun updatePlan(id: Long, req: PlanRequest): PlanReminder = call { ApiClient.api.updatePlan(id, req) }

    suspend fun planDone(id: Long): PlanReminder = call { ApiClient.api.planDone(id) }

    suspend fun deletePlan(id: Long) = run { ApiClient.api.deletePlan(id) }

    suspend fun importDevice(req: DeviceImportRequest): Int = call { ApiClient.api.importDevice(req) }

    suspend fun deviceData(metric: String? = null): List<DeviceData> = call { ApiClient.api.deviceData(metric) }

    suspend fun timelineDay(date: String? = null): DayTimeline = call { ApiClient.api.timelineDay(date) }

    suspend fun timelineWeek(end: String? = null): WeekData = call { ApiClient.api.timelineWeek(end) }

    suspend fun topics(): List<Topic> = call { ApiClient.api.topics() }

    suspend fun chat(message: String): ChatResult = call { ApiClient.api.chat(ChatRequest(message)) }

    suspend fun tries(): List<InterestTry> = call { ApiClient.api.tries() }

    suspend fun createTry(req: TryRequest): InterestTry = call { ApiClient.api.createTry(req) }

    suspend fun completeTry(id: Long, enjoyment: Int, energyChange: Double?): InterestTry =
        call { ApiClient.api.completeTry(id, CompleteTryRequest(enjoyment, energyChange)) }

    suspend fun review(): List<ReviewItem> = call { ApiClient.api.review() }

    suspend fun safetyCheck(text: String): SafetyResult = call { ApiClient.api.safetyCheck(SafetyRequest(text)) }

    suspend fun safetyRules(): List<SafetyRule> = call { ApiClient.api.safetyRules() }

    suspend fun knowledge(keyword: String? = null): List<KnowledgeItem> = call { ApiClient.api.knowledge(keyword) }

    suspend fun preferences(): PreferencesView = call { ApiClient.api.preferences() }

    suspend fun closeTag(tag: String) = run { ApiClient.api.closeTag(TagRequest(tag)) }

    suspend fun reopenTag(tag: String) = run { ApiClient.api.reopenTag(TagRequest(tag)) }

    suspend fun health(): Map<String, Any?> = call { ApiClient.api.health() }

    suspend fun adminOffline(enabled: Boolean): Any? = call { ApiClient.api.adminOffline(enabled) }

    suspend fun adminScoreAll(): Any? = call { ApiClient.api.adminScoreAll() }

    suspend fun adminResetDemo(): Any? = call { ApiClient.api.adminResetDemo() }

    suspend fun clearDemoDevice(): Any? = call { ApiClient.api.clearDemoDevice() }
}