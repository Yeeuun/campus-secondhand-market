package com.campusmarket.m08admin;

import com.campusmarket.m01auth.service.CurrentUserService;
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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:category-admin;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m08-category-test-schema.sql"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoryAdminApplicationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM category WHERE parent_id IS NOT NULL");
        jdbc.update("DELETE FROM category");
        jdbc.update("DELETE FROM `user` WHERE id IN (81, 82)");
        jdbc.update("INSERT INTO `user`(id,email,nickname,role,status,registered_at,updated_at) VALUES "
                + "(81,'admin@mail.szpu.edu.cn','管理员','admin','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),"
                + "(82,'user@mail.szpu.edu.cn','同学','user','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO category(id,name,level,enabled) VALUES (1,'教材',1,FALSE)");
        jdbc.update("INSERT INTO category(id,parent_id,name,level,enabled) VALUES (2,1,'课本',2,FALSE)");
    }

    @Test
    void categoryErrorResponsesPreserveStatusCodeAndMessage() throws Exception {
        mvc.perform(post("/api/v1/admin/categories").with(actor(81)).with(csrf())
                        .contentType("application/json")
                        .content("""
                                {"name":"教材","enabled":true,"reason":"验收"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_NAME_EXISTS"))
                .andExpect(jsonPath("$.message").value("同级分类名称已存在。"));

        mvc.perform(post("/api/v1/admin/categories").with(actor(81)).with(csrf())
                        .contentType("application/json")
                        .content("""
                                {"parentId":2,"name":"三级分类","enabled":false,"reason":"验收"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CATEGORY_DEPTH_EXCEEDED"))
                .andExpect(jsonPath("$.message").value("分类最多支持两级，二级分类不能继续添加子分类。"));
    }

    @Test
    void childCannotBeEnabledUntilParentIsEnabled() throws Exception {
        mvc.perform(patch("/api/v1/admin/categories/2/status").with(actor(81)).with(csrf())
                        .contentType("application/json").content("{\"enabled\":true,\"reason\":\"验收\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PARENT_CATEGORY_DISABLED"))
                .andExpect(jsonPath("$.message").value("父分类已停用，不能启用其二级分类。"));
        assertEquals(Boolean.FALSE, jdbc.queryForObject("SELECT enabled FROM category WHERE id=2", Boolean.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Integer.class));

        for (long id : List.of(1L, 2L)) {
            mvc.perform(patch("/api/v1/admin/categories/{id}/status", id).with(actor(81)).with(csrf())
                            .contentType("application/json").content("{\"enabled\":true,\"reason\":\"验收\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(true));
        }
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Integer.class));
    }

    @Test
    void auditPagesIncludeRecordsBeyondFirstHundred() throws Exception {
        for (int id = 1; id <= 105; id++) {
            jdbc.update("INSERT INTO audit_log(id,actor_id,target_type,target_id,action,reason,created_at) "
                    + "VALUES (?,81,'category',1,'CATEGORY_UPDATED','验收','2026-12-17 10:00:00')", id);
        }
        mvc.perform(get("/api/v1/admin/audit-logs?page=2&size=100").with(actor(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(105))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(5))
                .andExpect(jsonPath("$.data.items[0].id").value(5))
                .andExpect(jsonPath("$.data.items[4].id").value(1));
    }

    @Test
    void adminApiDistinguishesMissingSessionFromMissingPermission() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
        mvc.perform(get("/api/v1/admin/categories").with(actor(82)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private RequestPostProcessor actor(long id) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new CurrentUserService.Principal(id), "", List.of()));
    }
}
