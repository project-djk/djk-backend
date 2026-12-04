package com.djk.domain.keyword.service;

import com.djk.domain.keyword.dto.KeywordTrendIndex;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.TrendIndexForecast;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.keyword.repository.TrendIndexForecastRepository;
import com.djk.domain.keyword.repository.TrendIndexHistoryRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 트렌드 지수 그래프. 실측값은 TREND_INDEX_HISTORY, 예측값은 AI 배치가 저장한 TREND_INDEX_FORECAST 에서 읽는다 (ADR-0007).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordTrendIndexService {

    private final KeywordRepository keywordRepository;
    private final TrendIndexHistoryRepository trendIndexHistoryRepository;
    private final TrendIndexForecastRepository trendIndexForecastRepository;

    public KeywordTrendIndex getTrendIndex(long keywordId, TrendPeriod period, boolean includeForecast) {
        Keyword keyword = keywordRepository.findById(keywordId)
                .orElseThrow(() -> new ResourceNotFoundException("해당 키워드를 찾을 수 없습니다."));
        List<TrendIndexForecast> forecast = includeForecast
                ? trendIndexForecastRepository.findLatestForecast(keywordId)
                : List.of();
        return new KeywordTrendIndex(keyword, period, history(keywordId, period), forecast);
    }

    /**
     * 키워드의 가장 최근 측정 시각부터 period 일 전까지 (양 끝 포함).
     * 배치가 늦어져도 그래프가 비지 않도록 현재 시각이 아니라 데이터 시각을 기준으로 센다.
     */
    private List<TrendIndexHistory> history(long keywordId, TrendPeriod period) {
        return trendIndexHistoryRepository.findLatestMeasuredAt(keywordId)
                .map(latest -> trendIndexHistoryRepository.findByKeywordIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(
                        keywordId, latest.minusDays(period.days()), latest))
                .orElse(List.of());
    }
}
