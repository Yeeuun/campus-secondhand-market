package com.campusmarket.m08admin;

import com.campusmarket.m01auth.service.CurrentUserService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin-product-detail;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql,classpath:m08-category-test-schema.sql",
        "d.scheduler.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminProductDetailTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM item_image");
        jdbc.update("DELETE FROM item");
        jdbc.update("DELETE FROM `user`");
        jdbc.update("INSERT INTO `user`(id,email,nickname,role,status,registered_at,updated_at) VALUES "
                + "(81,'admin@mail.szpu.edu.cn','管理员','admin','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),"
                + "(82,'seller@mail.szpu.edu.cn','卖家','user','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),"
                + "(83,'viewer@mail.szpu.edu.cn','路人','user','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,description,status,audit_status) "
                + "VALUES (7,82,1,'教材',12,2,'完整描述','on_sale','pending')");
        jdbc.update("INSERT INTO item_image(item_id,url,sort_no,is_cover) VALUES "
                + "(7,'/uploads/202612/front.jpg',0,1),(7,'/uploads/202612/back.jpg',1,0)");
    }

    @ParameterizedTest
    @ValueSource(strings = {"on_sale", "sold", "off_shelf"})
    void adminCanReadAllImagesAndDescriptionWithoutChangingPublicationState(String itemStatus) throws Exception {
        jdbc.update("UPDATE item SET status=?,audit_status=?,off_shelf_source='admin' WHERE id=7", itemStatus,
                "off_shelf".equals(itemStatus) ? "rejected" : "pending");
        mvc.perform(get("/api/v1/items/7").with(actor(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").value("完整描述"))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.seller.nickname").value("卖家"))
                .andExpect(jsonPath("$.data.status").value(itemStatus))
                .andExpect(jsonPath("$.data.restricted").value(false));
        assertEquals(itemStatus, jdbc.queryForObject("SELECT status FROM item WHERE id=7", String.class));
    }

    @Test
    void anonymousAndUnrelatedUserCannotReadRemovedProduct() throws Exception {
        jdbc.update("UPDATE item SET status='off_shelf',off_shelf_source='admin',audit_status='rejected' WHERE id=7");
        mvc.perform(get("/api/v1/items/7")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/items/7").with(actor(83))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/items/999").with(actor(81))).andExpect(status().isNotFound());
    }

    @Test
    void adminAuditListIncludesTheActualCover() throws Exception {
        mvc.perform(get("/api/v1/admin/items/audit").with(actor(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].coverUrl").value("/uploads/202612/front.jpg"));
    }

    private RequestPostProcessor actor(long id) {
        return authentication(new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(id), "", List.of()));
    }
}
