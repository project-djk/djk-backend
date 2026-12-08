package com.djk.domain.keyword.service;

import com.djk.domain.keyword.dto.KeywordRelations;
import com.djk.domain.keyword.dto.RelationGraph;
import com.djk.domain.keyword.dto.RelationSort;
import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordRelation;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 키워드 연관어 조회. 연관 관계는 방향이 있다: 이 키워드가 기준(keyword_id)인 row 만 본다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordRelationService {

    private final KeywordRepository keywordRepository;

    /** 연관어 랭킹용. 연관도 sort 방향으로 최대 limit 개. */
    public KeywordRelations getRelations(long keywordId, RelationSort sort, int limit) {
        Keyword keyword = findKeyword(keywordId);
        return new KeywordRelations(keyword, keywordRepository.findRelations(keywordId, sort, limit));
    }

    /**
     * 연관어 그래프용. 기준 키워드에서 depth 단계까지 펼친다 (ADR-0009).
     * 1단계는 기준 키워드의 연관어 limit 개, 2단계부터는 앞 단계에서 새로 추가된 노드마다 childLimit 개를 연관도 높은 순으로 고른다.
     * 노드는 처음 발견된 단계에 한 번만 두고, 펼치다 만난 관계는 대상이 이미 있는 노드여도 모두 엣지로 둔다.
     */
    public RelationGraph getRelationGraph(long keywordId, int depth, int limit, int childLimit) {
        Keyword root = findKeyword(keywordId);
        List<RelationGraph.Node> nodes = new ArrayList<>();
        List<KeywordRelation> edges = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        nodes.add(new RelationGraph.Node(root, 0));
        visited.add(root.getId());

        List<Long> frontier = List.of(root.getId());
        for (int level = 1; level <= depth && !frontier.isEmpty(); level++) {
            Map<Long, List<KeywordRelation>> relationsByKeywordId =
                    keywordRepository.findTopRelations(frontier, level == 1 ? limit : childLimit);
            List<Long> next = new ArrayList<>();
            for (Long sourceId : frontier) {
                for (KeywordRelation relation : relationsByKeywordId.getOrDefault(sourceId, List.of())) {
                    edges.add(relation);
                    Keyword target = relation.getRelatedKeyword();
                    if (visited.add(target.getId())) {
                        nodes.add(new RelationGraph.Node(target, level));
                        next.add(target.getId());
                    }
                }
            }
            frontier = next;
        }
        return new RelationGraph(nodes, edges);
    }

    private Keyword findKeyword(long keywordId) {
        return keywordRepository.findById(keywordId)
                .orElseThrow(() -> new ResourceNotFoundException("해당 키워드를 찾을 수 없습니다."));
    }
}
