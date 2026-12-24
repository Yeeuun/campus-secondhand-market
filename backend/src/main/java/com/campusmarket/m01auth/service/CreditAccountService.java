package com.campusmarket.m01auth.service;

import com.campusmarket.m09credit.service.CreditAccountPort;
import com.campusmarket.integration.abcd.support.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** M01 owns user.credit_score; M09 joins the same datasource transaction. */
@Service @Profile("!m09-isolated-test")
public class CreditAccountService implements CreditAccountPort {
    private final JdbcTemplate jdbc;
    public CreditAccountService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private int read(long id,boolean lock) {
        return jdbc.query("SELECT credit_score FROM `user` WHERE id=?"+(lock?" FOR UPDATE":""),
            (r,n)->r.getInt(1),id).stream().findFirst()
            .orElseThrow(()->new BusinessException(404,"USER_NOT_FOUND","用户不存在"));
    }
    public int score(long id) { return read(id,false); }
    public int lockScore(long id) { return read(id,true); }
    public void saveScore(long id,int score) { jdbc.update("UPDATE `user` SET credit_score=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",score,id); }
    public java.util.List<Long> userIds(long afterId,int limit) {
        return jdbc.queryForList("SELECT id FROM `user` WHERE id>? ORDER BY id LIMIT ?",Long.class,afterId,limit);
    }
}
