package com.djk.domain.keyword.service;

import com.djk.domain.category.repository.CategoryRepository;
import com.djk.domain.keyword.dto.KeywordSearchCondition;
import com.djk.domain.keyword.dto.KeywordSearchHit;
import com.djk.domain.keyword.dto.KeywordSearchResult;
import com.djk.domain.keyword.dto.KeywordSearchRow;
import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.ranking.dto.ReferenceBatch;
import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.domain.ranking.service.RankingQueryService;
import com.djk.global.exception.ResourceNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 키워드 상세 검색. 검색 대상은 기준 배치의 TREND·POTENTIAL·RISING 스냅샷에 든 키워드다 (CONTEXT.md "검색 대상 키워드").
 * 조건에 맞는 키워드 한 페이지를 먼저 뽑고, 그 키워드들의 상세 정보는 묶어서 따로 조회한다 (N+1 없음).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordSearchService {

    private final KeywordRepository keywordRepository;
    private final RankingSnapshotRepository rankingSnapshotRepository;
    private final RankingQueryService rankingQueryService;
    private final CategoryRepository categoryRepository;

    /** 항목마다 보여주는 연관어 개수. */
    private static final int RELATED_KEYWORD_LIMIT = 4;

    public KeywordSearchResult search(KeywordSearchCondition condition) {
        if (condition.categoryId() != null && !categoryRepository.existsById(condition.categoryId())) {
            throw new ResourceNotFoundException("해당 카테고리를 찾을 수 없습니다.");
        }
        ReferenceBatch batch = rankingQueryService.findReferenceBatch(condition.date());
        if (batch.snapshotAt() == null) {
            return KeywordSearchResult.empty(batch, condition);
        }
        SnapshotTimes snapshotTimes = batch.snapshotTimes();
        List<KeywordSearchRow> rows = keywordRepository.search(condition, snapshotTimes);
        long total = keywordRepository.countSearch(condition, snapshotTimes);
        return new KeywordSearchResult(batch, condition.page(), condition.size(), total,
                toHits(rows, batch, condition.period()));
    }

    private List<KeywordSearchHit> toHits(List<KeywordSearchRow> rows, ReferenceBatch batch, TrendPeriod period) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> keywordIds = rows.stream().map(row -> row.keyword().getId()).toList();
        List<Long> snapshotIds = rows.stream().flatMap(KeywordSearchRow::snapshots).map(RankingSnapshot::getId).toList();
        Map<Long, Set<BadgeType>> badges = rankingSnapshotRepository.findBadgeTypesBySnapshotIds(snapshotIds);
        Map<Long, Integer> previousTrendRanks = previousRanks(RankingType.TREND, batch, keywordIds);
        Map<Long, Integer> previousPotentialRanks = previousRanks(RankingType.POTENTIAL, batch, keywordIds);
        Map<Long, List<String>> categories = keywordRepository.findCategoryNames(keywordIds);
        Map<Long, List<String>> relatedKeywords =
                keywordRepository.findTopRelatedKeywordNames(keywordIds, RELATED_KEYWORD_LIMIT);
        // trendLine 은 기준 배치 시각까지의 과거 period 다.
        LocalDateTime snapshotAt = batch.snapshotAt();
        Map<Long, List<TrendIndexHistory>> trendLines = keywordRepository.findTrendHistories(
                keywordIds, snapshotAt.minusDays(period.days()), snapshotAt);

        return rows.stream()
                .map(row -> {
                    Long keywordId = row.keyword().getId();
                    return new KeywordSearchHit(
                            row.keyword(),
                            categories.getOrDefault(keywordId, List.of()),
                            relatedKeywords.getOrDefault(keywordId, List.of()),
                            List.copyOf(badges.getOrDefault(keywordId, Set.of())),
                            RankEntry.of(row.trend(), previousTrendRanks),
                            RankEntry.of(row.potential(), previousPotentialRanks),
                            trendLines.getOrDefault(keywordId, List.of()));
                })
                .toList();
    }

    /** 기준 배치 바로 이전 그 유형 스냅샷에서의 키워드별 순위. 이전 스냅샷이 없으면 비어 있다. */
    private Map<Long, Integer> previousRanks(RankingType rankingType, ReferenceBatch batch, List<Long> keywordIds) {
        LocalDateTime previousAt = rankingSnapshotRepository.findPreviousSnapshotTime(rankingType, batch.snapshotAt());
        if (previousAt == null) {
            return Map.of();
        }
        return rankingSnapshotRepository.findRankPositions(rankingType, previousAt, keywordIds);
    }
}
