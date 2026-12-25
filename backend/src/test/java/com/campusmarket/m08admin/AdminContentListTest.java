package com.campusmarket.m08admin;

import com.campusmarket.m06review.repository.JdbcReviewRepository;
import com.campusmarket.m11wanted.WantedPostModerationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

class AdminContentListTest {
    @Test
    void serverFiltersReviewsAndWantedPostsBeforePagination() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:admin-content-list;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa", "");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE review (id BIGINT PRIMARY KEY, order_id BIGINT, level VARCHAR(20), "
                + "content VARCHAR(200), is_hidden BOOLEAN, created_at TIMESTAMP)");
        jdbc.execute("CREATE TABLE wanted_post (id BIGINT PRIMARY KEY, title VARCHAR(100), "
                + "description VARCHAR(200), status VARCHAR(20), created_at TIMESTAMP)");
        jdbc.update("INSERT INTO review VALUES (1,10,'good','教材很好',FALSE,CURRENT_TIMESTAMP),"
                + "(2,11,'bad','教材破损',TRUE,CURRENT_TIMESTAMP),"
                + "(3,12,'bad','虚假评价',FALSE,CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO wanted_post VALUES (1,'求教材','高数', 'open',CURRENT_TIMESTAMP),"
                + "(2,'求耳机','蓝牙', 'off_shelf',CURRENT_TIMESTAMP),"
                + "(3,'求教材二','英语', 'closed',CURRENT_TIMESTAMP)");

        var reviews = new JdbcReviewRepository(jdbc, new ObjectMapper());
        var reviewPage = reviews.listForModeration("visible", "教材", 1, 0);
        assertEquals(1, reviewPage.total());
        assertEquals(1, reviewPage.items().get(0).id());
        assertTrue(reviews.isHidden(2));
        var posts = new WantedPostModerationService(jdbc);
        var postPage = posts.listForModeration("all", "求教材", 1, 0);
        assertEquals(2, postPage.total());
        assertEquals(1, postPage.items().size());
        assertEquals("closed", posts.listForModeration("closed", "", 20, 0).items().get(0).status());
    }
}
