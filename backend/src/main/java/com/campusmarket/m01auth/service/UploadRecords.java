package com.campusmarket.m01auth.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.campusmarket.common.BusinessException;

/** A owns shared upload metadata. Other modules use this service, never its table. */
@Service
public class UploadRecords {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public UploadRecords(JdbcTemplate jdbc, Clock clock) { this.jdbc=jdbc; this.clock=clock; }
    public void record(long owner, String usage, String url) {
        jdbc.update("INSERT INTO upload_record(owner_id,`usage`,url,created_at) VALUES(?,?,?,?)",
                owner,usage,url,LocalDateTime.now(clock));
    }
    public void requireOwnedReviewImages(long owner, List<String> urls) {
        for (String url : urls) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM upload_record WHERE owner_id=? AND `usage`='review' AND url=?",
                    Integer.class,owner,url)!=1) {
                throw new BusinessException(400,"INVALID_IMAGE","返图不存在、用途不符或不属于当前用户");
            }
        }
    }
}
