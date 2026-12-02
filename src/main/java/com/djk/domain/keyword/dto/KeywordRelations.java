package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordRelation;
import java.util.List;

/**
 * 기준 키워드와 그 키워드의 연관 관계들 (정렬된 순서). 연관도는 DB 스케일(0~1) 그대로다.
 */
public record KeywordRelations(Keyword keyword, List<KeywordRelation> relations) {
}
