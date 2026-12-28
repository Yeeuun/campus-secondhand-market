package com.campusmarket.integration.abcd;

import com.campusmarket.integration.abcd.support.BusinessException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Integration-owned metadata; does not read A/B tables or alter their upload services. */
@Service
public class UploadRecords {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public UploadRecords(JdbcTemplate jdbc, Clock clock) {
        this.jdbc=jdbc; this.clock=clock.withZone(java.time.ZoneId.of("Asia/Shanghai"));
    }
    public void record(long owner,String usage,String url) {
        jdbc.update("INSERT INTO upload_record(owner_id,`usage`,url,created_at) VALUES(?,?,?,?)",
                owner,usage,url,LocalDateTime.now(clock));
    }
    public void requireOwnedReviewImages(long owner,List<String> urls) {
        for (String url : urls) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM upload_record WHERE owner_id=? AND `usage`='review' AND url=?",
                    Integer.class,owner,url)!=1) {
                throw new BusinessException(400,"INVALID_IMAGE","返图不存在、用途不符或不属于当前用户");
            }
        }
    }
}
