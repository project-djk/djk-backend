package com.djk.domain.ranking.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 조회의 기준 배치와 그 앞뒤로 배치가 있는 날짜 (ADR-0011).
 *
 * @param snapshotAt 기준 배치 시각. date 가 없으면 최신 배치, 있으면 그 날짜가 끝나기 전의 가장 늦은 배치. 없으면 null
 * @param prevDate   기준 배치보다 이전 날짜 가운데 배치가 있는 가장 늦은 날짜. 없으면 null
 * @param nextDate   기준 배치보다 이후 날짜 가운데 배치가 있는 가장 이른 날짜. 없으면 null
 */
public record ReferenceBatch(LocalDateTime snapshotAt, LocalDate prevDate, LocalDate nextDate) {

    /** 배치가 하나도 없을 때. date 가 있어도 prevDate·nextDate 가 없다. */
    public static ReferenceBatch none() {
        return new ReferenceBatch(null, null, null);
    }

    /** 세 유형 모두 기준 배치 시각을 가리킨다. 기준 배치가 없으면 비어 있다. */
    public SnapshotTimes snapshotTimes() {
        return SnapshotTimes.ofBatch(snapshotAt);
    }
}
