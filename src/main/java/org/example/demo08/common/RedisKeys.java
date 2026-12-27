package org.example.demo08.common;

import java.time.Duration;

/**
 * M16 统一 Redis Key 规范与 TTL 常量（严格对齐 API-CONTRACT.md 第四节）。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    /** 登录会话 Token: mall:token:{uuid}，有效期 24 小时 */
    public static final String TOKEN_PREFIX = "mall:token:";
    public static final Duration TOKEN_TTL = Duration.ofHours(24);

    /** 图书详情旁路缓存: mall:book:detail:{bookId}，有效期 30 分钟；空值防穿透 60 秒 */
    public static final String BOOK_DETAIL_PREFIX = "mall:book:detail:";
    public static final Duration BOOK_DETAIL_TTL = Duration.ofMinutes(30);
    public static final String NULL_CACHE_VALUE = "NULL";
    public static final Duration NULL_CACHE_TTL = Duration.ofSeconds(60);

    /** 下单幂等防重: mall:order:idem:{userId}:{idemKey}，有效期 5 分钟 */
    public static final String ORDER_IDEM_PREFIX = "mall:order:idem:";
    public static final Duration ORDER_IDEM_TTL = Duration.ofMinutes(5);

    public static String tokenKey(String token) {
        return TOKEN_PREFIX + token;
    }

    public static String bookDetailKey(Long bookId) {
        return BOOK_DETAIL_PREFIX + bookId;
    }

    public static String orderIdemKey(Long userId, String idemKey) {
        return ORDER_IDEM_PREFIX + userId + ":" + idemKey;
    }
}
