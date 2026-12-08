package com.djk.domain.keyword.dto;

import com.djk.domain.ranking.dto.ReferenceBatch;
import java.util.List;

/**
 * 키워드 상세 검색 결과 한 페이지. 점수는 DB 스케일(0~1) 그대로다.
 *
 * @param batch 검색에 쓴 기준 배치와 그 앞뒤로 배치가 있는 날짜
 */
public record KeywordSearchResult(
        ReferenceBatch batch, int page, int size, long totalElements, List<KeywordSearchHit> hits) {

    public static KeywordSearchResult empty(ReferenceBatch batch, KeywordSearchCondition condition) {
        return new KeywordSearchResult(batch, condition.page(), condition.size(), 0, List.of());
    }

    public int totalPages() {
        return (int) ((totalElements + size - 1) / size);
    }
}
