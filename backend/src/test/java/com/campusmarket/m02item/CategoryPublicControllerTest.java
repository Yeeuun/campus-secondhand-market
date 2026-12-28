package com.campusmarket.m02item;

import com.campusmarket.m01auth.service.CurrentUserService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B 侧公共分类接口（/api/v1/categories）验收：只返回启用分类，且父分类停用时其子分类一并隐藏。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:category-public;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m08-category-test-schema.sql"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoryPublicControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM category WHERE parent_id IS NOT NULL");
        jdbc.update("DELETE FROM category");
        jdbc.update("DELETE FROM `user` WHERE id = 82");
        jdbc.update("INSERT INTO `user`(id,email,nickname,role,status,registered_at,updated_at) VALUES "
                + "(82,'user@mail.szpu.edu.cn','同学','user','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        // 1 停用的一级分类，其子分类 2 即使启用也不应出现在公共列表里
        jdbc.update("INSERT INTO category(id,name,level,sort_order,enabled) VALUES (1,'教材',1,0,FALSE)");
        jdbc.update("INSERT INTO category(id,parent_id,name,level,sort_order,enabled) VALUES (2,1,'课本',2,0,TRUE)");
        // 3 启用的一级分类，子分类 4 启用（可见）、5 停用（隐藏）
        jdbc.update("INSERT INTO category(id,name,level,sort_order,enabled) VALUES (3,'数码',1,1,TRUE)");
        jdbc.update("INSERT INTO category(id,parent_id,name,level,sort_order,enabled) VALUES (4,3,'耳机',2,0,TRUE)");
        jdbc.update("INSERT INTO category(id,parent_id,name,level,sort_order,enabled) VALUES (5,3,'手机',2,1,FALSE)");
    }

    @Test
    void publicListReturnsOnlyUsableCategories() throws Exception {
        mvc.perform(get("/api/v1/categories").with(actor(82)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(3))
                .andExpect(jsonPath("$.data[0].name").value("数码"))
                .andExpect(jsonPath("$.data[0].enabled").value(true))
                .andExpect(jsonPath("$.data[1].id").value(4))
                .andExpect(jsonPath("$.data[1].parentId").value(3));
    }

    @Test
    void publicListRequiresLogin() throws Exception {
        mvc.perform(get("/api/v1/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }

    private RequestPostProcessor actor(long id) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new CurrentUserService.Principal(id), "", List.of()));
    }
}