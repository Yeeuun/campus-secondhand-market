package com.campusmarket.m09credit.service;

/** M01 adapter owns user.credit_score. All methods join the caller's JDBC transaction.
 * lockScore must SELECT FOR UPDATE the user row, and throw 404 for a missing user.
 * New registrations use the database default 100. Do not reset existing balances on login.
 */
public interface CreditAccountPort {
    int score(long userId);
    int lockScore(long userId);
    void saveScore(long userId, int score);
    java.util.List<Long> userIds(long afterId, int limit);
}
