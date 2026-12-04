package com.djk.domain.keyword.dto;

import java.util.Arrays;

/**
 * 트렌드 지수 시계열의 조회 기간. API 값은 "7D" / "14D" / "30D" / "90D" 다.
 * 14D 는 트렌드 지수 그래프에서만 받는다 (스파크라인 API 들은 {@link #CODE_PATTERN}).
 */
public enum TrendPeriod {
    DAYS_7("7D", 7),
    DAYS_14("14D", 14),
    DAYS_30("30D", 30),
    DAYS_90("90D", 90);

    /** 스파크라인(trendLine) API 의 파라미터 검증용. 14D 를 뺀 값 목록이다. */
    public static final String CODE_PATTERN = "7D|30D|90D";

    /** 트렌드 지수 그래프 API 의 파라미터 검증용. 값 목록과 같아야 한다. */
    public static final String GRAPH_CODE_PATTERN = "7D|14D|30D|90D";

    private final String code;
    private final int days;

    TrendPeriod(String code, int days) {
        this.code = code;
        this.days = days;
    }

    public String code() {
        return code;
    }

    public int days() {
        return days;
    }

    public static TrendPeriod fromCode(String code) {
        return Arrays.stream(values())
                .filter(period -> period.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("알 수 없는 period: " + code));
    }
}
