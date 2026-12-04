package com.djk.domain.keyword.repository;

import com.djk.domain.keyword.entity.TrendIndexHistory;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 한 키워드의 트렌드 지수 실측값 조회. 두 쿼리 모두 UNIQUE (keyword_id, measured_at) 인덱스로 끝난다. */
public interface TrendIndexHistoryRepository extends JpaRepository<TrendIndexHistory, Long> {

    @Query("select max(h.measuredAt) from TrendIndexHistory h where h.keyword.id = :keywordId")
    Optional<LocalDateTime> findLatestMeasuredAt(@Param("keywordId") long keywordId);

    /** from, to 모두 포함. measured_at 오름차순. */
    List<TrendIndexHistory> findByKeywordIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(long keywordId,
                                                                                     LocalDateTime from,
                                                                                     LocalDateTime to);
}
