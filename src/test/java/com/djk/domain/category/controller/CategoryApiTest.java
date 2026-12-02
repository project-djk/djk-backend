package com.djk.domain.category.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.support.MySqlTestContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(MySqlTestContainer.class)
class CategoryApiTest {

    private static final String URL = "/api/v1/categories";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM KEYWORD_CATEGORY");
        jdbcTemplate.update("DELETE FROM CATEGORY");
    }

    @Test
    @DisplayName("전체 카테고리를 id 오름차순으로 내려준다")
    void returnsAllCategoriesOrderedById() throws Exception {
        long dessert = insertCategory("디저트");
        long food = insertCategory("음식");

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.message").value("카테고리 목록을 조회하였습니다."))
                .andExpect(jsonPath("$.details.categories.length()").value(2))
                .andExpect(jsonPath("$.details.categories[0].categoryId").value(dessert))
                .andExpect(jsonPath("$.details.categories[0].name").value("디저트"))
                .andExpect(jsonPath("$.details.categories[1].categoryId").value(food))
                .andExpect(jsonPath("$.details.categories[1].name").value("음식"));
    }

    @Test
    @DisplayName("카테고리가 없으면 200 과 빈 배열을 내려준다")
    void returnsEmptyWhenNoCategory() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.details.categories.length()").value(0));
    }

    private long insertCategory(String name) {
        jdbcTemplate.update("INSERT INTO CATEGORY (name) VALUES (?)", name);
        return jdbcTemplate.queryForObject("SELECT id FROM CATEGORY WHERE name = ?", Long.class, name);
    }
}
