package com.djk.domain.category.dto;

import com.djk.domain.category.entity.Category;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record CategoryListResponse(
        @Schema(description = "전체 카테고리 (id 오름차순). 없으면 빈 배열") List<Item> categories) {

    @Schema(name = "CategoryItem")
    public record Item(
            @Schema(example = "1") Long categoryId,
            @Schema(example = "음식") String name) {

        static Item from(Category category) {
            return new Item(category.getId(), category.getName());
        }
    }

    public static CategoryListResponse from(List<Category> categories) {
        return new CategoryListResponse(categories.stream().map(Item::from).toList());
    }
}
