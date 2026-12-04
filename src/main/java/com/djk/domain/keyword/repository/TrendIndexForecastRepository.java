package com.djk.domain.keyword.repository;

import com.djk.domain.keyword.entity.TrendIndexForecast;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TrendIndexForecastRepository extends JpaRepository<TrendIndexForecast, Long> {

    /**
     * 키워드의 가장 최근 예측(최신 forecasted_at)을 target_at 오름차순으로. 예측이 없으면 빈 목록.
     * 두 쿼리 모두 (keyword_id, forecasted_at[, target_at]) 인덱스로 끝난다.
     */
    default List<TrendIndexForecast> findLatestForecast(long keywordId) {
        return findLatestForecastedAt(keywordId)
                .map(forecastedAt -> findByKeywordIdAndForecastedAtOrderByTargetAtAsc(keywordId, forecastedAt))
                .orElse(List.of());
    }

    @Query("select max(f.forecastedAt) from TrendIndexForecast f where f.keyword.id = :keywordId")
    Optional<LocalDateTime> findLatestForecastedAt(@Param("keywordId") long keywordId);

    List<TrendIndexForecast> findByKeywordIdAndForecastedAtOrderByTargetAtAsc(long keywordId,
                                                                              LocalDateTime forecastedAt);
}
