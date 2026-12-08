package com.djk.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.support.MySqlTestContainer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(MySqlTestContainer.class)
class OpenApiLocalProfileTest {

    private static final String RECOMMENDED = "$.paths['/api/v1/keywords/recommended'].get";
    private static final String SEARCH = "$.paths['/api/v1/keywords/search'].get";
    private static final String DETAIL = "$.paths['/api/v1/keywords/{keywordId}'].get";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("local 프로파일에서는 API 문서에 추천 검색어 API 와 limit 제약이 나온다")
    void documentsRecommendedKeywordApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("DJK 트렌드 분석기 API"))
                .andExpect(jsonPath(RECOMMENDED + ".summary").value("메인 추천 검색어 조회"))
                .andExpect(jsonPath(RECOMMENDED + ".parameters[0].name").value("limit"))
                .andExpect(jsonPath(RECOMMENDED + ".parameters[0].schema.minimum").value(1))
                .andExpect(jsonPath(RECOMMENDED + ".parameters[0].schema.maximum").value(100))
                .andExpect(jsonPath(RECOMMENDED + ".parameters[0].schema.default").value(10))
                .andExpect(jsonPath(RECOMMENDED + ".responses['400']").exists());
    }

    @Test
    @DisplayName("200 응답 스키마는 ApiResponse 래퍼와 추천 검색어 항목의 예시 값을 보여준다")
    void documentsResponseSchemaWithWrapper() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(RECOMMENDED + ".responses['200'].content['*/*'].schema['$ref']")
                        .value("#/components/schemas/ApiResponseRecommendedKeywordsResponse"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseRecommendedKeywordsResponse.properties.isSuccess.type")
                        .value("boolean"))
                .andExpect(jsonPath("$.components.schemas.RecommendedKeywordItem.properties.trendScore.example")
                        .value(82.34))
                .andExpect(jsonPath("$.components.schemas.RecommendedKeywordsResponse.properties.snapshotAt.example")
                        .value("2026-07-24T09:00:00"));
    }

    @Test
    @DisplayName("상세 검색 API 는 파라미터 기본값·제약, 에러 응답, 항목 스키마 예시를 문서에 보여준다")
    void documentsKeywordSearchApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(SEARCH + ".summary").value("키워드 상세 검색"))
                .andExpect(jsonPath(SEARCH + ".parameters[?(@.name == 'period')].schema.default").value("7D"))
                .andExpect(jsonPath(SEARCH + ".parameters[?(@.name == 'sort')].schema.enum[2]").value("LATEST"))
                .andExpect(jsonPath(SEARCH + ".parameters[?(@.name == 'size')].schema.maximum").value(100))
                .andExpect(jsonPath(SEARCH + ".parameters[?(@.name == 'trendMin')].description").exists())
                .andExpect(jsonPath(SEARCH + ".responses['400']").exists())
                .andExpect(jsonPath(SEARCH + ".responses['404']").exists())
                .andExpect(jsonPath(SEARCH + ".responses['200'].content['*/*'].schema['$ref']")
                        .value("#/components/schemas/ApiResponseKeywordSearchResponse"))
                .andExpect(jsonPath("$.components.schemas.KeywordSearchTrend.properties.trendScore.example")
                        .value(82.34));
    }

    @Test
    @DisplayName("키워드 상세 조회 API 는 200 응답 스키마(ApiResponse 래퍼와 예시), keywordId 제약, 에러 응답을 문서에 보여준다")
    void documentsKeywordDetailApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(DETAIL + ".summary").value("키워드 상세 조회"))
                .andExpect(jsonPath(DETAIL + ".parameters[0].name").value("keywordId"))
                .andExpect(jsonPath(DETAIL + ".parameters[0].in").value("path"))
                .andExpect(jsonPath(DETAIL + ".parameters[0].schema.minimum").value(1))
                .andExpect(jsonPath(DETAIL + ".responses['400']").exists())
                .andExpect(jsonPath(DETAIL + ".responses['404']").exists())
                .andExpect(jsonPath(DETAIL + ".responses['200'].content['*/*'].schema['$ref']")
                        .value("#/components/schemas/ApiResponseKeywordDetailResponse"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseKeywordDetailResponse.properties.details['$ref']")
                        .value("#/components/schemas/KeywordDetailResponse"))
                .andExpect(jsonPath("$.components.schemas.KeywordDetailResponse.properties.searchScore.example")
                        .value(96.0))
                .andExpect(jsonPath("$.components.schemas.KeywordDetailRank.properties.rankChange.example")
                        .value(17))
                .andExpect(jsonPath("$.components.schemas.KeywordDetailTopRelation.properties.relevanceScore.example")
                        .value(98.0));
    }

    @Test
    @DisplayName("local 프로파일에서는 Swagger UI 를 열 수 있다")
    void servesSwaggerUi() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("랭킹 API 는 문서에 없고, 상세 검색은 date 파라미터와 prevDate·nextDate 를 문서에 보여준다")
    void documentsSearchByDateInsteadOfRankingApis() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/v1/rankings/trend']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/rankings/potential']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/rankings/rising']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/keywords/search'].get.parameters[?(@.name == 'date')]").exists())
                .andExpect(jsonPath("$.components.schemas.KeywordSearchResponse.properties.prevDate").exists())
                .andExpect(jsonPath("$.components.schemas.KeywordSearchResponse.properties.nextDate").exists());
        for (String path : new String[] {"trend", "rising", "potential"}) {
            mockMvc.perform(get("/api/v1/rankings/" + path))
                    .andExpect(status().isNotFound());
        }
    }
}
