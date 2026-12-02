package com.djk.domain.category.service;

import com.djk.domain.category.entity.Category;
import com.djk.domain.category.repository.CategoryRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryQueryService {

    private final CategoryRepository categoryRepository;

    /** 전체 카테고리를 id 오름차순으로. */
    public List<Category> getAll() {
        return categoryRepository.findAll(Sort.by("id"));
    }
}
