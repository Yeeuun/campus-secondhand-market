package com.campusmarket.integration.m09fixture;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m06review.dto.OrderSnapshot;
import com.campusmarket.m06review.service.OrderPort;
import com.campusmarket.m07report.service.TargetPort;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Fixture-only adapters. Never access other modules' tables in integration/production. */
@org.springframework.boot.test.context.TestConfiguration
@org.springframework.context.annotation.Profile({"demo","test"})
public class DemoJdbcAdapters {
    @Bean @ConditionalOnMissingBean(OrderPort.class)
    OrderPort orderPort(JdbcTemplate jdbc) {
        return new OrderPort() {
            public OrderSnapshot lock(long id) {
                return jdbc.query("SELECT id,item_id,buyer_id,seller_id,status,completed_at FROM trade_order WHERE id=? FOR UPDATE",(r,n)->new OrderSnapshot(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getString(5),r.getTimestamp(6)==null?null:r.getTimestamp(6).toLocalDateTime()),id).stream().findFirst().orElseThrow(()->new BusinessException(404,"ORDER_NOT_FOUND","订单不存在"));
            }
            public List<Long> overdueIds(LocalDateTime cutoff,long afterId,int limit) {
                return jdbc.queryForList("SELECT o.id FROM trade_order o WHERE o.id>? AND o.status='completed' AND o.completed_at<=? AND (NOT EXISTS (SELECT 1 FROM review r WHERE r.order_id=o.id AND r.from_user_id=o.buyer_id) OR NOT EXISTS (SELECT 1 FROM review r WHERE r.order_id=o.id AND r.from_user_id=o.seller_id)) ORDER BY o.id LIMIT ?",Long.class,afterId,cutoff,limit);
            }
        };
    }
    @Bean @ConditionalOnMissingBean(TargetPort.class)
    TargetPort targetPort(JdbcTemplate jdbc,OrderPort orders) {
        return (actor,type,id,orderId)-> {
            String table=switch(type) {case "item"->"item";case "user"->"`user`";case "order"->"trade_order";default->throw BusinessException.invalid("举报对象类型不支持");};
            if(jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE id=?",Integer.class,id)==0) throw new BusinessException(404,"TARGET_NOT_FOUND","举报对象不存在");
            Long related="order".equals(type)?Long.valueOf(id):orderId;
            if(related!=null) {
                if("order".equals(type) && orderId!=null && orderId.longValue()!=id) throw BusinessException.invalid("关联订单与举报订单不一致");
                var o=orders.lock(related);
                if(!o.involves(actor)) throw BusinessException.forbidden();
                if("item".equals(type) && o.itemId()!=id || "user".equals(type) && (!o.involves(id) || actor==id)) throw BusinessException.invalid("关联订单与举报对象不匹配");
            }
        };
    }
}
