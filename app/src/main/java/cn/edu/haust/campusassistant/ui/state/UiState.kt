package cn.edu.haust.campusassistant.ui.state

/**
 * 三态 + 叠加态 —— 契约 §5。
 *
 * 硬规则：
 *   · loading = 首次加载无缓存 → 骨架屏
 *   · empty   = 请求成功但为空 → 必须说明是哪种空
 *   · error   = 请求失败且无缓存 → 必须区分原因
 *   · stale   = **叠加态**，不是第四态：有缓存但刷新失败
 *
 * 所以 stale 用 Sealed 之外的布尔字段表达，绝不是其中一个分支。
 */
sealed interface UiState<out T> {
    /** 首次加载，无缓存 */
    data object Loading : UiState<Nothing>

    /** 有数据（可能同时 stale） */
    data class Success<T>(
        val data: T,
        /** 有缓存但最近一次刷新失败 —— 叠加态，不是 error */
        val stale: Boolean = false,
        /** 数据的年龄（秒），来自 ageSec；仅显示用，不参与判定 */
        val ageSec: Long? = null,
    ) : UiState<T>

    /** 加载成功但为空 */
    data class Empty(val reason: EmptyReason) : UiState<Nothing>

    /** 失败且无缓存可用 */
    data class Error(val reason: ErrorReason) : UiState<Nothing>
}

/**
 * 空状态必须说明是哪种空（契约 §5.1）—— 不能只说「暂无数据」。
 */
enum class EmptyReason {
    /** 真的没有任何站点 */
    NO_DATA,

    /** 有站点，但当前筛选条件下没有 */
    FILTERED_OUT,

    /** 运营商未接入 / 数据源离线 */
    NOT_CONNECTED,
}

/**
 * 错误必须区分原因（契约 §5.1）。对应 §5.2 的错误码映射。
 */
enum class ErrorReason {
    /** 网络不可达 */
    NETWORK,

    /** 401：清凭证，不重试 */
    UNAUTHORIZED,

    /** 403：无权限，不重试 */
    FORBIDDEN,

    /** 404：资源不存在 */
    NOT_FOUND,

    /** 429：限流，按 Retry-After 或指数退避 */
    RATE_LIMITED,

    /** 5xx：保留旧数据，标 stale */
    SERVER,

    /** 其它未知 */
    UNKNOWN,
}
