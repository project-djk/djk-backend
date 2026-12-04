package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.TrendIndexForecast;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import java.util.List;

/**
 * 트렌드 지수 그래프 조회 결과. 점수는 DB 스케일(0~1) 그대로다.
 *
 * @param history  measured_at 오름차순. 없으면 빈 목록
 * @param forecast 최신 forecasted_at 의 예측, target_at 오름차순. 예측이 없거나 요청하지 않았으면 빈 목록
 */
public record KeywordTrendIndex(
        Keyword keyword,
        TrendPeriod period,
        List<TrendIndexHistory> history,
        List<TrendIndexForecast> forecast) {
}
