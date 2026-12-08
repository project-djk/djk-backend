package com.djk.domain.ranking.repository;

import com.djk.domain.ranking.dto.RankingRow;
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

    /**
     * 최신 배치의 snapshot_at 을 SQL 한 번에 가져와 세 유형 모두에 둔다.
     * AI 배치는 한 배치의 세 유형을 같은 snapshot_at 으로 한 트랜잭션에 저장한다 (ADR-0007).
     * 그래서 최신 배치에 0건인 유형은 이전 배치로 돌아가지 않고 빈 결과가 된다.
     */
    SnapshotTimes findLatestSnapshotTimes();

    /** 최신 배치의 snapshot_at. 배치가 하나도 없으면 null. */
    LocalDateTime findLatestBatchTime();

    /** before 이전(미포함) 가장 늦은 배치의 snapshot_at. 없으면 null. */
    LocalDateTime findLatestBatchTimeBefore(LocalDateTime before);

    /** from 이후(포함) 가장 이른 배치의 snapshot_at. 없으면 null. */
    LocalDateTime findEarliestBatchTimeFrom(LocalDateTime from);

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

    /**
     * 키워드 전체를 한 목록으로 offset 부터 limit 개 가져온다. 순위는 snapshotAt 의 그 유형 스냅샷 기준이다.
     * 순서: 순위 있는 키워드(rank_position 오름차순) → 순위 없는 키워드(historyUntil 이전(포함) 가장 최근 트렌드 지수
     * 내림차순, 이력이 없으면 맨 뒤) → 동점은 keyword_id 오름차순.
     * snapshotAt 이 null(기준 배치가 없음)이면 모든 키워드가 순위 없는 키워드다. historyUntil 이 null 이면 지수가 모두 null 이다.
     * categoryId 가 있으면 그 카테고리에 속한 키워드만 남긴다 (순위는 그대로).
     */
    List<RankingRow> findRankingRowsWithUnranked(RankingType rankingType, LocalDateTime snapshotAt,
                                                 LocalDateTime historyUntil, Long categoryId, long offset, int limit);

    /** findRankingRowsWithUnranked 와 같은 조건의 전체 키워드 수. */
    long countKeywords(Long categoryId);

    /** 유형별 스냅샷(snapshotTimes)의 그 키워드들 row 에 붙은 뱃지를 키워드별로 중복 없이 모은다. 뱃지가 없는 키워드는 키가 없다. */
    Map<Long, Set<BadgeType>> findBadgeTypesInSnapshots(Collection<Long> keywordIds, SnapshotTimes snapshotTimes);

    /** 유형별 스냅샷(snapshotTimes, 보통 최신 배치)에서 그 키워드 row 에 붙은 뱃지. 스냅샷 row 를 함께 가져온다. 순서는 정하지 않는다. */
    List<RankingSnapshotBadge> findBadgesOfSnapshots(long keywordId, SnapshotTimes snapshotTimes);
}
