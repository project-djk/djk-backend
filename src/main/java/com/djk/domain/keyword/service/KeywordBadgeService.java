package com.djk.domain.keyword.service;

import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 키워드 뱃지 조회. 최신 배치(snapshot_at)의 랭킹 유형별 스냅샷에서 그 키워드 row 에 붙은 뱃지만 본다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordBadgeService {

    /** 랭킹 유형 enum 순서 → 뱃지 enum 순서. */
    private static final Comparator<RankingSnapshotBadge> ORDER = Comparator
            .comparing((RankingSnapshotBadge badge) -> badge.getRankingSnapshot().getRankingType())
            .thenComparing(RankingSnapshotBadge::getBadgeType);

    private final KeywordRepository keywordRepository;
    private final RankingSnapshotRepository rankingSnapshotRepository;

    public List<RankingSnapshotBadge> getBadges(long keywordId) {
        if (!keywordRepository.existsById(keywordId)) {
            throw new ResourceNotFoundException("해당 키워드를 찾을 수 없습니다.");
        }
        return rankingSnapshotRepository
                .findBadgesOfSnapshots(keywordId, rankingSnapshotRepository.findLatestSnapshotTimes())
                .stream()
                .sorted(ORDER)
                .toList();
    }
}
