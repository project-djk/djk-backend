package com.djk.domain.keyword.repository;

import com.djk.domain.keyword.entity.KeywordForecast;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KeywordForecastRepository extends JpaRepository<KeywordForecast, Long> {

    /**
     * 한 배치(forecasted_at)에서 그 키워드의 예측을 target_at 오름차순으로. 없으면 빈 목록.
     * UNIQUE (keyword_id, forecasted_at, target_at) 인덱스 범위 조회로 끝나고, 따로 정렬하지 않는다.
     */
    List<KeywordForecast> findByKeywordIdAndForecastedAtOrderByTargetAtAsc(long keywordId,
                                                                           LocalDateTime forecastedAt);
}
