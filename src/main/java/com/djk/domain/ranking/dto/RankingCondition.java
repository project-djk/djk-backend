package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.ranking.entity.RankingType;

/**
 * 랭킹 조회 조건. 컨트롤러에서 검증을 마친 값이다.
 *
 * @param categoryId null 이면 조건 없음
 * @param period     trendLine 의 기간. 키워드를 거르지 않는다
 */
public record RankingCondition(RankingType rankingType, Long categoryId, TrendPeriod period, int page, int size) {

    public long offset() {
        return (long) page * size;
    }
}
