package com.djk.domain.keyword.dto;

import com.djk.domain.ranking.dto.ReferenceBatch;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 키워드 상세 검색 결과 한 페이지. 점수는 DB 스케일(0~1) 그대로다.
 *
 * @param snapshotAt 기준 배치 시각. 기준 배치가 없으면 null
 * @param prevDate   기준 배치보다 이전 날짜 가운데 배치가 있는 가장 늦은 날짜. 없으면 null
 * @param nextDate   기준 배치보다 이후 날짜 가운데 배치가 있는 가장 이른 날짜. 없으면 null
 */
public record KeywordSearchResult(
        LocalDateTime snapshotAt, LocalDate prevDate, LocalDate nextDate,
        int page, int size, long totalElements, List<KeywordSearchHit> hits) {

    public static KeywordSearchResult empty(ReferenceBatch batch, KeywordSearchCondition condition) {
        return new KeywordSearchResult(batch.snapshotAt(), batch.prevDate(), batch.nextDate(),
                condition.page(), condition.size(), 0, List.of());
    }

    public int totalPages() {
        return (int) ((totalElements + size - 1) / size);
    }
}
