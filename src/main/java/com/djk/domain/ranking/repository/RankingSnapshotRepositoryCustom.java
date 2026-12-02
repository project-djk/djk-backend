package com.djk.domain.ranking.repository;

import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** QueryDSL 로 작성하는 조회 (ADR-0005). */
public interface RankingSnapshotRepositoryCustom {

    /** 한 랭킹 유형의 최신 스냅샷(snapshot_at 최댓값) row 를 순위 순서로, 키워드까지 SQL 한 번에 가져온다. */
    List<RankingSnapshot> findLatestSnapshotRows(RankingType rankingType, int limit);

    /** 랭킹 유형별 최신 snapshot_at 을 SQL 한 번에 가져온다. */
    SnapshotTimes findLatestSnapshotTimes();

    /** 같은 유형에서 before 바로 이전 스냅샷의 snapshot_at. 없으면 null. */
    LocalDateTime findPreviousSnapshotTime(RankingType rankingType, LocalDateTime before);

    /** 한 스냅샷(유형 + snapshot_at)에서 키워드별 순위. 그 스냅샷에 없는 키워드는 키가 없다. */
    Map<Long, Integer> findRankPositions(RankingType rankingType, LocalDateTime snapshotAt, Collection<Long> keywordIds);

    /** 한 스냅샷(유형 + snapshot_at)에서 그 키워드의 row. 없으면 null. */
    RankingSnapshot findSnapshotRow(RankingType rankingType, LocalDateTime snapshotAt, long keywordId);

    /** 스냅샷 row 들에 붙은 뱃지를 키워드별로 중복 없이 모은다. 뱃지가 없는 키워드는 키가 없다. */
    Map<Long, Set<BadgeType>> findBadgeTypesBySnapshotIds(Collection<Long> rankingSnapshotIds);

    /**
     * 한 스냅샷(유형 + snapshot_at)의 row 를 순위 순으로 offset 부터 limit 개, 키워드까지 함께 가져온다.
     * categoryId 가 있으면 그 카테고리에 속한 키워드만 남긴다 (순위는 그대로).
     */
    List<RankingSnapshot> findSnapshotPage(RankingType rankingType, LocalDateTime snapshotAt, Long categoryId,
                                           long offset, int limit);

    /** findSnapshotPage 와 같은 조건의 전체 row 수. */
    long countSnapshotRows(RankingType rankingType, LocalDateTime snapshotAt, Long categoryId);

    /** 유형별 스냅샷(snapshotTimes)의 그 키워드들 row 에 붙은 뱃지를 키워드별로 중복 없이 모은다. 뱃지가 없는 키워드는 키가 없다. */
    Map<Long, Set<BadgeType>> findBadgeTypesInSnapshots(Collection<Long> keywordIds, SnapshotTimes snapshotTimes);

    /** 유형별 최신 스냅샷(latest)에서 그 키워드 row 에 붙은 뱃지. 스냅샷 row 를 함께 가져온다. 순서는 정하지 않는다. */
    List<RankingSnapshotBadge> findBadgesOfSnapshots(long keywordId, SnapshotTimes snapshotTimes);
}
