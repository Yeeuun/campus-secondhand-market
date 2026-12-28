package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.service.OrderBlockPort;
import com.campusmarket.m13block.service.BlockService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class M13OrderBlockAdapter implements OrderBlockPort {
    private final BlockService blocks;
    public M13OrderBlockAdapter(BlockService blocks) { this.blocks = blocks; }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean isEitherBlocked(long first, long second) {
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                || !Integer.valueOf(java.sql.Connection.TRANSACTION_READ_COMMITTED).equals(
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw new IllegalStateException("Block check requires a writable READ_COMMITTED transaction");
        return blocks.isEitherBlocked(first, second);
    }
}
