package com.selfpilot.server.common.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class DateTimeUtils {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Shanghai");

    private DateTimeUtils() {
    }

    public static LocalDate today() {
        return LocalDate.now(APP_ZONE);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(APP_ZONE);
    }
}
