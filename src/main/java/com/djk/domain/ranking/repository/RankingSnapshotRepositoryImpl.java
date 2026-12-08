package com.djk.domain.ranking.repository;

import static com.djk.domain.keyword.entity.QKeyword.keyword;
import static com.djk.domain.ranking.entity.QRankingSnapshot.rankingSnapshot;

import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.QRankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingType;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Predicate;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class RankingSnapshotRepositoryImpl implements RankingSnapshotRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public SnapshotTimes findLatestSnapshotTimes() {
        return SnapshotTimes.ofBatch(findLatestBatchTime());
    }

    @Override
    public LocalDateTime findLatestBatchTime() {
        return latestBatchTimeWithin(null);
    }

    @Override
    public LocalDateTime findLatestBatchTimeBefore(LocalDateTime before) {
        return latestBatchTimeWithin(rankingSnapshot.snapshotAt.lt(before));
    }

    @Override
    public LocalDateTime findEarliestBatchTimeFrom(LocalDateTime from) {
        return batchTimesByType(rankingSnapshot.snapshotAt.min(), rankingSnapshot.snapshotAt.goe(from)).stream()
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    /**
     * range 안에서 유형별 snapshot_at 집계값(MAX 또는 MIN). 그 범위에 row 가 없는 유형은 빠진다.
     * 유형별 집계는 (ranking_type, snapshot_at) 인덱스로 유형마다 한 번에 찾는다. 전체 집계를 바로 구하면 인덱스를 다 훑는다.
     */
    private List<LocalDateTime> batchTimesByType(Expression<LocalDateTime> aggregate, Predicate range) {
        return queryFactory
                .select(aggregate)
                .from(rankingSnapshot)
                .where(range)
                .groupBy(rankingSnapshot.rankingType)
                .fetch()
                .stream()
                .filter(Objects::nonNull)
                .toList();
    }

    /** range 안에서 가장 늦은 배치 시각. range 가 null 이면 전체. */
    private LocalDateTime latestBatchTimeWithin(Predicate range) {
        return batchTimesByType(rankingSnapshot.snapshotAt.max(), range).stream()
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    @Override
    public LocalDateTime findPreviousSnapshotTime(RankingType rankingType, LocalDateTime before) {
        return queryFactory
                .select(rankingSnapshot.snapshotAt.max())
                .from(rankingSnapshot)
                .where(rankingSnapshot.rankingType.eq(rankingType), rankingSnapshot.snapshotAt.lt(before))
                .fetchOne();
    }

    @Override
    public Map<Long, Integer> findRankPositions(RankingType rankingType, LocalDateTime snapshotAt,
                                                Collection<Long> keywordIds) {
        Map<Long, Integer> rankByKeywordId = new HashMap<>();
        queryFactory
                .select(rankingSnapshot.keyword.id, rankingSnapshot.rankPosition)
                .from(rankingSnapshot)
                .where(rankingSnapshot.rankingType.eq(rankingType),
                        rankingSnapshot.snapshotAt.eq(snapshotAt),
                        rankingSnapshot.keyword.id.in(keywordIds))
                .fetch()
                .forEach(row -> rankByKeywordId.put(
                        row.get(rankingSnapshot.keyword.id), row.get(rankingSnapshot.rankPosition)));
        return rankByKeywordId;
    }

    @Override
    public RankingSnapshot findSnapshotRow(RankingType rankingType, LocalDateTime snapshotAt, long keywordId) {
        return queryFactory
                .selectFrom(rankingSnapshot)
                .where(rankingSnapshot.rankingType.eq(rankingType),
                        rankingSnapshot.snapshotAt.eq(snapshotAt),
                        rankingSnapshot.keyword.id.eq(keywordId))
                .fetchOne();
    }

    @Override
    public Map<Long, Set<BadgeType>> findBadgeTypesBySnapshotIds(Collection<Long> rankingSnapshotIds) {
        QRankingSnapshotBadge badge = QRankingSnapshotBadge.rankingSnapshotBadge;
        Map<Long, Set<BadgeType>> badgesByKeywordId = new HashMap<>();
        queryFactory
                .select(badge.rankingSnapshot.keyword.id, badge.badgeType)
                .from(badge)
                .where(badge.rankingSnapshot.id.in(rankingSnapshotIds))
                .fetch()
                .forEach(row -> badgesByKeywordId
                        .computeIfAbsent(row.get(badge.rankingSnapshot.keyword.id),
                                id -> EnumSet.noneOf(BadgeType.class))
                        .add(row.get(badge.badgeType)));
        return badgesByKeywordId;
    }

    @Override
    public List<RankingSnapshot> findTopRows(RankingType rankingType, LocalDateTime snapshotAt, int limit) {
        return queryFactory
                .selectFrom(rankingSnapshot)
                .join(rankingSnapshot.keyword, keyword).fetchJoin()
                .where(rankingSnapshot.rankingType.eq(rankingType), rankingSnapshot.snapshotAt.eq(snapshotAt))
                .orderBy(rankingSnapshot.rankPosition.asc())
                .limit(limit)
                .fetch();
    }

    @Override
    public List<RankingSnapshotBadge> findBadgesOfSnapshots(long keywordId, SnapshotTimes snapshotTimes) {
        if (snapshotTimes.isEmpty()) {
            return List.of();
        }
        QRankingSnapshotBadge badge = QRankingSnapshotBadge.rankingSnapshotBadge;
        BooleanBuilder inSnapshots = new BooleanBuilder();
        snapshotTimes.byType().forEach((rankingType, snapshotAt) -> inSnapshots.or(
                rankingSnapshot.rankingType.eq(rankingType).and(rankingSnapshot.snapshotAt.eq(snapshotAt))));
        return queryFactory
                .selectFrom(badge)
                .join(badge.rankingSnapshot, rankingSnapshot).fetchJoin()
                .where(rankingSnapshot.keyword.id.eq(keywordId), inSnapshots)
                .fetch();
    }
}
