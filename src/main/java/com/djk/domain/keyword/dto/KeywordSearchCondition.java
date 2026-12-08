package com.djk.domain.keyword.dto;

import com.djk.domain.ranking.entity.BadgeType;
import java.time.LocalDate;
import java.util.List;

/**
 * 키워드 상세 검색 조건. 컨트롤러에서 검증을 마친 값이다.
 *
 * @param query      앞뒤 공백을 지운 검색어. 비어 있으면 null (조건 없음)
 * @param categoryId null 이면 조건 없음
 * @param badgeTypes 중복 없는 뱃지 필터. 이 뱃지만 가졌거나 이 뱃지를 모두 가진 키워드 (ADR-0010). 비어 있으면 조건 없음
 * @param period     trendLine 의 기간. 키워드를 거르지 않는다
 * @param trendRange 기준 배치 TREND 스냅샷의 트렌드 지수 범위
 * @param potentialRange 기준 배치 POTENTIAL 스냅샷의 Potential 점수 범위
 * @param risingOnly 기준 배치 RISING 스냅샷에 든 키워드만
 * @param sort       정렬 기준
 * @param date       기준 날짜. 그 날짜의 기준 배치로 검색한다 (ADR-0011). null 이면 최신 배치
 */
public record KeywordSearchCondition(
        String query,
        Long categoryId,
        List<BadgeType> badgeTypes,
        TrendPeriod period,
        ScoreRange trendRange,
        ScoreRange potentialRange,
        boolean risingOnly,
        KeywordSearchSort sort,
        LocalDate date,
        int page,
        int size) {

    public KeywordSearchCondition {
        query = query == null || query.isBlank() ? null : query.strip();
        badgeTypes = badgeTypes == null ? List.of() : badgeTypes.stream().distinct().toList();
    }

    public long offset() {
        return (long) page * size;
    }
}
