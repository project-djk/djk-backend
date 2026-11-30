package com.djk.domain.keyword.service;

import com.djk.domain.keyword.dto.KeywordRelations;
import com.djk.domain.keyword.dto.RelationSort;
import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.global.exception.ResourceNotFoundException;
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
        Keyword keyword = keywordRepository.findById(keywordId)
                .orElseThrow(() -> new ResourceNotFoundException("해당 키워드를 찾을 수 없습니다."));
        return new KeywordRelations(keyword, keywordRepository.findRelations(keywordId, sort, limit));
    }

    /** 연관어 그래프용. 연관도 높은 순으로 최대 limit 개. */
    public KeywordRelations getTopRelations(long keywordId, int limit) {
        return getRelations(keywordId, RelationSort.DESC, limit);
    }
}
