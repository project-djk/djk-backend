package com.djk.domain.category.controller;

import com.djk.domain.category.dto.CategoryListResponse;
import com.djk.domain.category.service.CategoryQueryService;
import com.djk.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "카테고리", description = "카테고리 조회 API")
@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryQueryService categoryQueryService;

    @Operation(
            summary = "카테고리 목록 조회",
            description = "검색·랭킹 필터에 쓰는 전체 카테고리를 id 오름차순으로 내려준다. 카테고리가 없으면 categories=[] 이다.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (결과가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @GetMapping
    public ApiResponse<CategoryListResponse> getCategories() {
        return ApiResponse.success("카테고리 목록을 조회하였습니다.",
                CategoryListResponse.from(categoryQueryService.getAll()));
    }
}
