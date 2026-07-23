package com.selfpilot.server.common.security;

import com.selfpilot.server.common.exception.BusinessException;

public final class UserContext {

    // ThreadLocal 可以把“当前请求的用户”绑定到当前线程，避免每个 Service 方法都传 CurrentUser 对象。
    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(CurrentUser currentUser) {
        HOLDER.set(currentUser);
    }

    public static CurrentUser get() {
        CurrentUser currentUser = HOLDER.get();
        if (currentUser == null) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return currentUser;
    }

    public static Long userId() {
        return get().id();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
