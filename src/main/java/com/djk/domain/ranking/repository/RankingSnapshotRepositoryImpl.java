package com.djk.domain.ranking.repository;

import static com.djk.domain.keyword.entity.QKeyword.keyword;
import static com.djk.domain.ranking.entity.QRankingSnapshot.rankingSnapshot;

import com.djk.domain.keyword.entity.QKeywordCategory;
import com.djk.domain.keyword.entity.QTrendIndexHistory;
import com.djk.domain.ranking.dto.RankingRow;
import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.QRankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingType;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.jpa.JPAExpressions;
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
        return latestOf(batchTimesByType(rankingSnapshot.snapshotAt.max(), null));
    }

    @Override
    public LocalDateTime findLatestBatchTimeBefore(LocalDateTime before) {
        return latestOf(batchTimesByType(rankingSnapshot.snapshotAt.max(), rankingSnapshot.snapshotAt.lt(before)));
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

    private static LocalDateTime latestOf(List<LocalDateTime> times) {
        return times.stream().max(Comparator.naturalOrder()).orElse(null);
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
    public List<RankingSnapshot> findSnapshotPage(RankingType rankingType, LocalDateTime snapshotAt, Long categoryId,
                                                  long offset, int limit) {
        return queryFactory
                .selectFrom(rankingSnapshot)
                .join(rankingSnapshot.keyword, keyword).fetchJoin()
                .where(rankingSnapshot.rankingType.eq(rankingType),
                        rankingSnapshot.snapshotAt.eq(snapshotAt),
                        inCategory(rankingSnapshot.keyword.id, categoryId))
                .orderBy(rankingSnapshot.rankPosition.asc())
                .offset(offset)
                .limit(limit)
                .fetch();
    }

    @Override
    public long countSnapshotRows(RankingType rankingType, LocalDateTime snapshotAt, Long categoryId) {
        Long count = queryFactory
                .select(rankingSnapshot.count())
                .from(rankingSnapshot)
                .where(rankingSnapshot.rankingType.eq(rankingType),
                        rankingSnapshot.snapshotAt.eq(snapshotAt),
                        inCategory(rankingSnapshot.keyword.id, categoryId))
                .fetchOne();
        return count == null ? 0 : count;
    }

    @Override
    public List<RankingRow> findRankingRowsWithUnranked(RankingType rankingType, LocalDateTime snapshotAt,
                                                        LocalDateTime historyUntil, Long categoryId, long offset,
                                                        int limit) {
        QTrendIndexHistory latestHistory = new QTrendIndexHistory("latestHistory");
        QTrendIndexHistory candidate = new QTrendIndexHistory("candidate");
        // 스냅샷이 하나도 없으면 snapshot_at(NOT NULL) IS NULL 로 아무 row 도 붙지 않게 한다.
        BooleanExpression atSnapshot = snapshotAt == null
                ? rankingSnapshot.snapshotAt.isNull()
                : rankingSnapshot.snapshotAt.eq(snapshotAt);
        // 키워드마다 historyUntil 이전 가장 최근 이력 하나. UNIQUE (keyword_id, measured_at) 라 키워드당 최대 한 row 다.
        // historyUntil 이 null 이면 measured_at(NOT NULL) IS NULL 로 어떤 이력도 붙지 않게 한다.
        BooleanExpression notAfterHistoryUntil = historyUntil == null
                ? candidate.measuredAt.isNull()
                : candidate.measuredAt.loe(historyUntil);
        return queryFactory
                .select(keyword, rankingSnapshot, latestHistory.trendScore)
                .from(keyword)
                .leftJoin(rankingSnapshot).on(rankingSnapshot.keyword.eq(keyword),
                        rankingSnapshot.rankingType.eq(rankingType), atSnapshot)
                .leftJoin(latestHistory).on(latestHistory.keyword.eq(keyword),
                        latestHistory.measuredAt.eq(JPAExpressions
                                .select(candidate.measuredAt.max())
                                .from(candidate)
                                .where(candidate.keyword.eq(keyword), notAfterHistoryUntil)))
                .where(inCategory(keyword.id, categoryId))
                .orderBy(rankingSnapshot.rankPosition.asc().nullsLast(),
                        latestHistory.trendScore.desc().nullsLast(),
                        keyword.id.asc())
                .offset(offset)
                .limit(limit)
                .fetch()
                .stream()
                .map(row -> new RankingRow(
                        row.get(keyword), row.get(rankingSnapshot), row.get(latestHistory.trendScore)))
                .toList();
    }

    @Override
    public long countKeywords(Long categoryId) {
        Long count = queryFactory
                .select(keyword.count())
                .from(keyword)
                .where(inCategory(keyword.id, categoryId))
                .fetchOne();
        return count == null ? 0 : count;
    }

    @Override
    public Map<Long, Set<BadgeType>> findBadgeTypesInSnapshots(Collection<Long> keywordIds,
                                                               SnapshotTimes snapshotTimes) {
        Map<Long, Set<BadgeType>> badgesByKeywordId = new HashMap<>();
        if (keywordIds.isEmpty() || snapshotTimes.isEmpty()) {
            return badgesByKeywordId;
        }
        QRankingSnapshotBadge badge = QRankingSnapshotBadge.rankingSnapshotBadge;
        BooleanBuilder inSnapshots = new BooleanBuilder();
        snapshotTimes.byType().forEach((rankingType, snapshotAt) -> inSnapshots.or(
                rankingSnapshot.rankingType.eq(rankingType).and(rankingSnapshot.snapshotAt.eq(snapshotAt))));
        queryFactory
                .select(rankingSnapshot.keyword.id, badge.badgeType)
                .from(badge)
                .join(badge.rankingSnapshot, rankingSnapshot)
                .where(rankingSnapshot.keyword.id.in(keywordIds), inSnapshots)
                .fetch()
                .forEach(row -> badgesByKeywordId
                        .computeIfAbsent(row.get(rankingSnapshot.keyword.id), id -> EnumSet.noneOf(BadgeType.class))
                        .add(row.get(badge.badgeType)));
        return badgesByKeywordId;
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

    /** keywordId 가 그 카테고리에 속하는지. categoryId 가 null 이면 조건 없음 (QueryDSL where 가 무시한다). */
    private BooleanExpression inCategory(NumberPath<Long> keywordId, Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        QKeywordCategory keywordCategory = QKeywordCategory.keywordCategory;
        return keywordId.in(JPAExpressions
                .select(keywordCategory.keyword.id)
                .from(keywordCategory)
                .where(keywordCategory.category.id.eq(categoryId)));
    }
}
