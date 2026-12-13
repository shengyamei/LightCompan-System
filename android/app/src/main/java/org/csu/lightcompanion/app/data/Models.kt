package org.csu.lightcompanion.app.data

/** 统一响应结构：{ code, message, data }，code=0 成功 */
data class ApiResponse<T>(
    val code: Int = -1,
    val message: String = "",
    val data: T? = null
)

// ---------- 账号 ----------
data class LoginRequest(val account: String, val password: String)
data class RegisterRequest(val account: String, val password: String, val nickname: String? = null)
data class LoginResult(
    val token: String? = null,
    val userId: Long? = null,
    val nickname: String? = null,
    val demo: Boolean = false
)
data class MeResult(
    val userId: Long? = null,
    val account: String? = null,
    val nickname: String? = null,
    val demo: Boolean = false
)

// ---------- 资料 ----------
data class UserProfile(
    val userId: Long? = null,
    val availableMinutes: Int? = null,
    val interests: String? = null,
    val socialPreference: String? = null,
    val musicPreference: String? = null,
    val bodyLimitations: String? = null,
    val preferenceWeights: String? = null
)
data class ProfileUpdate(
    val availableMinutes: Int? = null,
    val interests: String? = null,
    val socialPreference: String? = null,
    val musicPreference: String? = null,
    val bodyLimitations: String? = null
)

// ---------- 状态分 ----------
data class Factor(
    val dimension: String? = null,
    val score: Double = 0.0,
    val weight: Double = 0.0,
    val contribution: Double = 0.0
)
data class TodayStatus(
    val date: String? = null,
    val totalScore: Double? = null,
    val band: String? = null,
    val sleepScore: Double? = null,
    val activityScore: Double? = null,
    val moodScore: Double? = null,
    val bodyScore: Double? = null,
    val completeness: Double = 0.0,
    val baselineVersion: String? = null,
    val baseline: Double? = null,
    val factors: List<Factor> = emptyList(),
    val explanation: String? = null,
    val insufficient: Boolean = false
)
data class StateScore(
    val id: Long? = null,
    val scoreDate: String? = null,
    val sleepScore: Double? = null,
    val activityScore: Double? = null,
    val moodScore: Double? = null,
    val bodyScore: Double? = null,
    val totalScore: Double? = null,
    val completeness: Double? = null,
    val baselineVersion: String? = null
)

// ---------- 建议 ----------
data class SuggestionView(
    val id: Long = 0L,
    val title: String? = null,
    val durationMinutes: Int? = null,
    val tags: String? = null,
    val evidenceLevel: String? = null,
    val reason: String? = null,
    val safetyMode: Boolean = false
)
data class ActionRequest(val action: String)
data class CompleteRequest(val feedback: Int)

// ---------- 状态记录 ----------
data class CheckinRequest(
    val mood: String? = null,
    val energy: Int? = null,
    val fatigue: Int? = null,
    val sleepFeeling: String? = null,
    val bodySignals: String? = null,
    val note: String? = null
)
data class StateCheckin(
    val id: Long = 0L,
    val checkedAt: String? = null,
    val mood: String? = null,
    val energy: Int? = null,
    val fatigue: Int? = null,
    val sleepFeeling: String? = null,
    val bodySignals: String? = null,
    val note: String? = null
)
data class ActivityRequest(
    val activityType: String,
    val startTime: String,
    val durationMinutes: Int,
    val beforeState: Int? = null,
    val afterState: Int? = null
)
data class ActivityLog(
    val id: Long? = null,
    val activityType: String? = null,
    val startTime: String? = null,
    val durationMinutes: Int? = null,
    val beforeState: Int? = null,
    val afterState: Int? = null
)

// ---------- 计划 ----------
data class PlanRequest(
    val title: String,
    val type: String? = null,
    val remindTime: String? = null,
    val repeatRule: String? = null,
    val enabled: Boolean? = null
)
data class PlanReminder(
    val id: Long = 0L,
    val title: String? = null,
    val type: String? = null,
    val remindTime: String? = null,
    val repeatRule: String? = null,
    val enabled: Boolean = true,
    val lastDoneAt: String? = null
)

// ---------- 设备数据 ----------
data class DeviceImportRequest(
    val format: String,
    val deviceName: String? = null,
    val content: String,
    val demo: Boolean = false
)
data class DeviceData(
    val id: Long? = null,
    val source: String? = null,
    val deviceName: String? = null,
    val metric: String? = null,
    val value: Double? = null,
    val measuredAt: String? = null,
    val importedAt: String? = null,
    val isDemo: Boolean = false
)
data class DeviceSummary(
    val value: Double = 0.0,
    val source: String? = null,
    val count: Int = 0
)

// ---------- 时间线 ----------
data class SuggestionEvent(
    val id: Long? = null,
    val suggestionId: Long? = null,
    val shownAt: String? = null,
    val action: String? = null,
    val completedAt: String? = null,
    val feedback: Int? = null
)
data class DayTimeline(
    val date: String? = null,
    val checkins: List<StateCheckin> = emptyList(),
    val activities: List<ActivityLog> = emptyList(),
    val score: StateScore? = null,
    val suggestionEvents: List<SuggestionEvent> = emptyList(),
    val deviceSummary: Map<String, DeviceSummary> = emptyMap(),
    val insufficient: String? = null
)
data class Observation(
    val activityType: String? = null,
    val sampleSize: Int = 0,
    val avgEnergyChange: Double = 0.0,
    val conclusion: String? = null,
    val confounders: String? = null
)
data class WeekData(
    val start: String? = null,
    val end: String? = null,
    val scores: List<StateScore> = emptyList(),
    val observations: List<Observation> = emptyList(),
    val insufficient: String? = null
)

// ---------- 兴趣 ----------
data class Topic(
    val topic: String? = null,
    val title: String? = null,
    val desc: String? = null
)
data class ChatRequest(val message: String)
data class ChatResult(val reply: String? = null, val offline: Boolean = false)
data class TryRequest(
    val topic: String,
    val tryTitle: String,
    val plannedAt: String? = null
)
data class InterestTry(
    val id: Long = 0L,
    val topic: String? = null,
    val tryTitle: String? = null,
    val plannedAt: String? = null,
    val completedAt: String? = null,
    val enjoyment: Int? = null,
    val energyChange: Double? = null
)
data class CompleteTryRequest(val enjoyment: Int, val energyChange: Double? = null)
data class ReviewItem(
    val topic: String? = null,
    val count: Int = 0,
    val avgEnjoyment: Double = 0.0,
    val avgEnergyChange: Double = 0.0,
    val note: String? = null
)

// ---------- 安全与知识 ----------
data class SafetyRequest(val text: String)
data class SafetyResult(
    val redFlag: Boolean = false,
    val ruleId: String? = null,
    val level: String? = null,
    val message: String? = null
)
data class SafetyRule(
    val id: String? = null,
    val level: String? = null,
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    val message: String? = null
)
data class KnowledgeItem(
    val id: Long = 0L,
    val topic: String? = null,
    val possibleFactors: String? = null,
    val tryActions: String? = null,
    val redFlags: String? = null,
    val evidenceLevel: String? = null,
    val reviewer: String? = null
)

// ---------- 授权 ----------
data class DataSourceAuth(
    val id: Long = 0L,
    val sourceType: String? = null,
    val deviceName: String? = null,
    val authorized: Boolean = true,
    val lastSyncAt: String? = null
)
data class DataSourceRequest(
    val sourceType: String,
    val deviceName: String? = null,
    val authorized: Boolean? = null
)

// ---------- 偏好 ----------
data class PreferencesView(
    val weights: Map<String, Double> = emptyMap(),
    val closedTags: List<String> = emptyList(),
    val dimWeights: Map<String, Double> = emptyMap()
)
data class TagRequest(val tag: String)