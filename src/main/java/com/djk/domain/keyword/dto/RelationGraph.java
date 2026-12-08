package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordRelation;
import java.util.List;

/**
 * 연관어 그래프 탐색 결과. nodes 는 기준 키워드(depth 0)가 맨 앞이고 단계·발견 순서다.
 * edges 는 탐색 순서이며 연관도는 DB 스케일(0~1) 그대로다.
 */
public record RelationGraph(List<Node> nodes, List<KeywordRelation> edges) {

    /** 그래프 노드. depth 는 처음 발견된 가장 얕은 단계 (기준 키워드 0). */
    public record Node(Keyword keyword, int depth) {
    }
}
