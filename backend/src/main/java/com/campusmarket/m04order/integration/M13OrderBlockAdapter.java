package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderBlockPort;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Temporary bridge while M13 is maintained on A's branch. Resolve the exact public
 * BlockService contract when A is integrated. Missing integration fails closed.
 * Replace with constructor injection of BlockService after integrating A.
 */
@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class M13OrderBlockAdapter implements OrderBlockPort {
    private final ApplicationContext context;
    public M13OrderBlockAdapter(ApplicationContext context) { this.context = context; }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean isEitherBlocked(long first, long second) {
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                || !Integer.valueOf(java.sql.Connection.TRANSACTION_READ_COMMITTED).equals(
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw new IllegalStateException("Block check requires a writable READ_COMMITTED transaction");
        try {
            var type = Class.forName("com.campusmarket.m13block.service.BlockService");
            var service = context.getBean(type);
            return (boolean) type.getMethod("isEitherBlocked", long.class, long.class).invoke(service, first, second);
        } catch (ReflectiveOperationException | org.springframework.beans.BeansException e) {
            throw new OrderApplicationService.OrderBlockUnavailableException();
        }
    }
}
