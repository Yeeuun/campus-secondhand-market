package com.campusmarket.m09credit.service;

import com.campusmarket.m06review.service.ReviewModerationService;
import com.campusmarket.m09credit.repository.JdbcCreditMaintenance;
import com.campusmarket.m09credit.repository.JdbcCreditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;

/** Explicit, resumable maintenance. Cursor and each page commit together; only a clean reconciliation reopens writes. */
@Service
public class CreditBackfillService {
    private final ReviewModerationService reviews;
    private final CreditService credit;
    private final CreditAccountPort accounts;
    private final JdbcCreditRepository logs;
    private final JdbcCreditMaintenance maintenance;
    public CreditBackfillService(ReviewModerationService reviews,CreditService credit,CreditAccountPort accounts,
                                 JdbcCreditRepository logs,JdbcCreditMaintenance maintenance) {
        this.reviews=reviews; this.credit=credit; this.accounts=accounts; this.logs=logs; this.maintenance=maintenance;
    }
    public record Mismatch(long userId,int score,long ledgerBalance,int replayedBalance,String problem) {}
    public record Progress(long lastReviewId,boolean completed,long checkedUsers,long mismatchUsers,List<Mismatch> mismatches) {}
    public JdbcCreditMaintenance.State state() { return maintenance.state(); }
    @Transactional
    public JdbcCreditMaintenance.State start() {
        var current=maintenance.lock(true); // Wait for already-running scoring transactions to finish.
        if(!current.paused()) maintenance.save(true,0);
        return maintenance.state();
    }
    @Transactional
    public Progress runPage() {
        long cursor=maintenance.requireBackfill().lastReviewId();
        var page=reviews.history(cursor,100);
        for(var review:page) { credit.backfillReview(review); cursor=review.id(); }
        if(page.size()==100) {
            maintenance.save(true,cursor);
            return new Progress(cursor,false,0,0,List.of());
        }
        long checked=0,after=0,mismatched=0;
        var problems=new ArrayList<Mismatch>();
        while(true) {
            var users=accounts.userIds(after,100);
            if(users.isEmpty()) break;
            for(long user:users) {
                int score=accounts.lockScore(user),replayed=100;
                long ledger=100;
                boolean validHistory=true;
                for(var event:logs.reconciliationEvents(user)) {
                    ledger+=event.delta();
                    if(ledger!=event.balance() || ledger<0 || ledger>120) validHistory=false;
                    if(!event.voided() && !"hide".equals(event.source()))
                        replayed=Math.max(0,Math.min(120,replayed+event.weight()));
                }
                if(score<0 || score>120 || ledger!=score || replayed!=score || !validHistory || logs.hasDuplicateSources(user)) {
                    mismatched++;
                    if(problems.size()<100) problems.add(new Mismatch(user,score,ledger,replayed,"余额、实际流水、有效事件重放或来源唯一性不一致"));
                }
                checked++; after=user;
            }
        }
        boolean complete=mismatched==0;
        maintenance.save(!complete,cursor);
        return new Progress(cursor,complete,checked,mismatched,List.copyOf(problems));
    }
}
