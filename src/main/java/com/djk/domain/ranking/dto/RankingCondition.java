package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.ranking.entity.RankingType;
import java.time.LocalDate;

/**
 * 랭킹 조회 조건. 컨트롤러에서 검증을 마친 값이다.
 *
 * @param categoryId null 이면 조건 없음
 * @param date       기준 날짜 (KST). null 이면 최신 배치 기준
 * @param period     trendLine 의 기간. 키워드를 거르지 않는다
 */
public record RankingCondition(RankingType rankingType, Long categoryId, LocalDate date, TrendPeriod period, int page,
                               int size) {

    public long offset() {
        return (long) page * size;
    }
}
