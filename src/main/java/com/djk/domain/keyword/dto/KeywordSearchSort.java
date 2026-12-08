package com.djk.domain.keyword.dto;

/**
 * 상세 검색 정렬 기준. 값이 없는 키워드는 맨 뒤, 값이 같으면 keywordId 오름차순이다.
 */
public enum KeywordSearchSort {
    /** 최신 TREND 스냅샷의 순위(rank_position) 순. 트렌드 랭킹 화면과 같은 순서다. */
    TREND,
    /** 최신 POTENTIAL 스냅샷의 순위(rank_position) 순. 포텐셜 랭킹 화면과 같은 순서다. */
    POTENTIAL,
    /** 최초 수집 일시가 최근인 순. */
    LATEST
}
