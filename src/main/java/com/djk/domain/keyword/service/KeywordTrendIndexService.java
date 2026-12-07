package com.djk.domain.keyword.service;

import com.djk.domain.keyword.dto.KeywordTrendIndex;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordForecast;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.keyword.repository.KeywordForecastRepository;
import com.djk.domain.keyword.repository.TrendIndexHistoryRepository;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 트렌드 지수 그래프. 실측값은 TREND_INDEX_HISTORY, 예측값은 AI 배치가 저장한 KEYWORD_FORECAST 에서 읽는다 (ADR-0007).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordTrendIndexService {

    private final KeywordRepository keywordRepository;
    private final TrendIndexHistoryRepository trendIndexHistoryRepository;
    private final KeywordForecastRepository keywordForecastRepository;
    private final RankingSnapshotRepository rankingSnapshotRepository;

    public KeywordTrendIndex getTrendIndex(long keywordId, TrendPeriod period, boolean includeForecast) {
        Keyword keyword = keywordRepository.findById(keywordId)
                .orElseThrow(() -> new ResourceNotFoundException("해당 키워드를 찾을 수 없습니다."));
        List<KeywordForecast> forecast = includeForecast ? latestBatchForecast(keywordId) : List.of();
        return new KeywordTrendIndex(keyword, period, history(keywordId, period), forecast);
    }

    /**
     * 최신 배치의 예측. AI 배치는 랭킹 스냅샷과 예측을 같은 시각(forecasted_at = snapshot_at)으로
     * 한 트랜잭션에 저장한다 (ADR-0007). 최신 배치가 이 키워드를 예측하지 않았으면 이전 배치로 돌아가지 않고 빈 목록이다.
     */
    private List<KeywordForecast> latestBatchForecast(long keywordId) {
        // 세 유형 모두 같은 최신 배치 시각을 가리키므로 어느 유형으로 읽어도 같다.
        LocalDateTime batchAt = rankingSnapshotRepository.findLatestSnapshotTimes().of(RankingType.TREND);
        if (batchAt == null) {
            return List.of();
        }
        return keywordForecastRepository.findByKeywordIdAndForecastedAtOrderByTargetAtAsc(keywordId, batchAt);
    }

    /**
     * 키워드의 가장 최근 측정 시각(기준 시각)으로부터 최근 period 일: 기준 시각 - N일 < measured_at <= 기준 시각.
     * 시작 시각은 빼므로 하루 단위 데이터면 14D 는 정확히 14개다.
     * 배치가 늦어져도 그래프가 비지 않도록 현재 시각이 아니라 데이터 시각을 기준으로 센다.
     */
    private List<TrendIndexHistory> history(long keywordId, TrendPeriod period) {
        return trendIndexHistoryRepository.findLatestMeasuredAt(keywordId)
                .map(latest -> trendIndexHistoryRepository.findInPeriod(
                        keywordId, latest.minusDays(period.days()), latest))
                .orElse(List.of());
    }
}
