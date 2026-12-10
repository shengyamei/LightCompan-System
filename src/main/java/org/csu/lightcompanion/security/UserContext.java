package org.csu.lightcompanion.security;

import org.csu.lightcompanion.common.BizException;

/**
 * 当前登录用户上下文（ThreadLocal），由 {@link AuthInterceptor} 写入/清理。
 */
public final class UserContext {

    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId) {
        USER_ID.set(userId);
    }

    /** 可能为 null（匿名请求） */
    public static Long get() {
        return USER_ID.get();
    }

    /** 必须登录：未登录抛 401 */
    public static Long require() {
        Long userId = USER_ID.get();
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
        return userId;
    }

    public static void clear() {
        USER_ID.remove();
    }
}
