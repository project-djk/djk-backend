package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.KeywordForecast;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record KeywordTrendIndexResponse(
        @Schema(example = "40") Long keywordId,
        @Schema(example = "두바이 초콜릿") String keywordName,
        @Schema(description = "요청한 조회 기간", example = "30D") String period,
        @Schema(description = "트렌드 지수 실측값. 키워드의 가장 최근 측정 시각으로부터 최근 period 일 (시작 시각 미포함), 측정 시각 오름차순. 없으면 빈 배열")
        List<HistoryPoint> history,
        @Schema(description = "최신 배치(forecasted_at = 최신 snapshot_at)의 예측값, 예측 대상 시각 오름차순. 최신 배치에 이 키워드 예측이 없거나 forecast=false 면 빈 배열")
        List<ForecastPoint> forecast) {

    @Schema(name = "TrendIndexHistoryPoint")
    public record HistoryPoint(
            @Schema(description = "측정 시각 (KST, 오프셋 없음)", example = "2026-07-24T09:00:00") LocalDateTime measuredAt,
            @Schema(description = "트렌드 지수 (0~100, 반올림하지 않음)", example = "96.0") BigDecimal trendScore,
            @Schema(description = "직전 측정 대비 변화량(%). 없으면 null", example = "4.5", nullable = true)
            BigDecimal changeRate) {

        static HistoryPoint from(TrendIndexHistory history) {
            return new HistoryPoint(history.getMeasuredAt(), toScore100(history.getTrendScore()),
                    history.getChangeRate());
        }
    }

    @Schema(name = "TrendIndexForecastPoint")
    public record ForecastPoint(
            @Schema(description = "예측 대상 시각 (target_at, KST, 오프셋 없음)", example = "2026-07-26T09:00:00")
            LocalDateTime measuredAt,
            @Schema(description = "예측 트렌드 지수 (0~100, 반올림하지 않음)", example = "99.0") BigDecimal trendScore) {

        static ForecastPoint from(KeywordForecast forecast) {
            return new ForecastPoint(forecast.getTargetAt(), toScore100(forecast.getPredictedScore()));
        }
    }

    public static KeywordTrendIndexResponse from(KeywordTrendIndex result) {
        return new KeywordTrendIndexResponse(
                result.keyword().getId(),
                result.keyword().getKeywordName(),
                result.period().code(),
                result.history().stream().map(HistoryPoint::from).toList(),
                result.forecast().stream().map(ForecastPoint::from).toList());
    }

    /** 0~1 → 0~100. 이 API 의 점수 환산은 여기 한 곳에서만 한다. */
    private static BigDecimal toScore100(BigDecimal score) {
        return score.movePointRight(2);
    }
}
