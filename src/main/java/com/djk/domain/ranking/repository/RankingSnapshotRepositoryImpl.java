package com.djk.domain.ranking.repository;

import static com.djk.domain.keyword.entity.QKeyword.keyword;
import static com.djk.domain.ranking.entity.QRankingSnapshot.rankingSnapshot;

import com.djk.domain.keyword.entity.QKeywordCategory;
import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.QRankingSnapshot;
import com.djk.domain.ranking.entity.QRankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingType;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class RankingSnapshotRepositoryImpl implements RankingSnapshotRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<RankingSnapshot> findLatestSnapshotRows(RankingType rankingType, int limit) {
        QRankingSnapshot latest = new QRankingSnapshot("latest");
        return queryFactory
                .selectFrom(rankingSnapshot)
                .join(rankingSnapshot.keyword, keyword).fetchJoin()
                .where(rankingSnapshot.rankingType.eq(rankingType),
                        rankingSnapshot.snapshotAt.eq(JPAExpressions
                                .select(latest.snapshotAt.max())
                                .from(latest)
                                .where(latest.rankingType.eq(rankingType))))
                .orderBy(rankingSnapshot.rankPosition.asc())
                .limit(limit)
                .fetch();
    }

    @Override
    public SnapshotTimes findLatestSnapshotTimes() {
        List<Tuple> rows = queryFactory
                .select(rankingSnapshot.rankingType, rankingSnapshot.snapshotAt.max())
                .from(rankingSnapshot)
                .groupBy(rankingSnapshot.rankingType)
                .fetch();
        Map<RankingType, LocalDateTime> byType = new EnumMap<>(RankingType.class);
        for (Tuple row : rows) {
            byType.put(row.get(rankingSnapshot.rankingType), row.get(rankingSnapshot.snapshotAt.max()));
        }
        return new SnapshotTimes(byType);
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
                        inCategory(categoryId))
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
                        inCategory(categoryId))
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

    /** null 이면 조건 없음 (QueryDSL where 가 무시한다). */
    private BooleanExpression inCategory(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        QKeywordCategory keywordCategory = QKeywordCategory.keywordCategory;
        return rankingSnapshot.keyword.id.in(JPAExpressions
                .select(keywordCategory.keyword.id)
                .from(keywordCategory)
                .where(keywordCategory.category.id.eq(categoryId)));
    }
}
