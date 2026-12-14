package com.campusmarket.integration.abcd;

import com.campusmarket.common.BusinessException;
import com.campusmarket.common.security.ActorPort;
import com.campusmarket.m01auth.service.*;
import com.campusmarket.m02item.service.ItemQueryPort;
import com.campusmarket.m02item.service.ReviewQueryPort;
import com.campusmarket.m06review.repository.JdbcReviewRepository;
import com.campusmarket.m06review.service.*;
import com.campusmarket.m07report.service.TargetPort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CsrfToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Configuration
public class DAdapters {
    @Bean ActorPort teamActor(CurrentUserService current) {
        return new ActorPort() {
            public long requireUser(HttpServletRequest request) { return current.requireCurrentUserId(); }
            public void requireCsrf(HttpServletRequest request) {
                Object raw=request.getAttribute(CsrfToken.class.getName());
                if (!(raw instanceof CsrfToken token) || request.getHeader(token.getHeaderName())==null
                        || !MessageDigest.isEqual(token.getToken().getBytes(StandardCharsets.UTF_8),
                        request.getHeader(token.getHeaderName()).getBytes(StandardCharsets.UTF_8))) {
                    throw new BusinessException(403,"CSRF_INVALID","请刷新页面凭据后重试");
                }
            }
        };
    }
    @Bean ImagePort teamImages(UploadRecords uploads) { return uploads::requireOwnedReviewImages; }
    @Bean ReviewQueryPort itemReviews(JdbcReviewRepository reviews, UserDirectoryService users) {
        return (item,limit)->reviews.list(item,null,Math.max(0,Math.min(limit,50)),0).items().stream().map(r->{
            var user=users.find(r.fromUserId());
            return new ReviewQueryPort.ReviewView(user==null?"":user.nickname(),r.level(),r.content(),r.createdAt(),r.isAutoGood());
        }).toList();
    }
    @Bean ProfileQueries.Reviews profileReviews(JdbcReviewRepository reviews, UserDirectoryService users) {
        return userId->new ProfileQueries.Section("AVAILABLE",reviews.list(null,userId,50,0).items().stream().map(r->{
            var author=users.find(r.fromUserId());
            return new PublicReview(r.id(),author==null?"":author.nickname(),r.level(),
                    r.isAutoGood() && (r.content()==null || r.content().isBlank())?"默认好评":r.content(),r.createdAt());
        }).toList());
    }
    public record PublicReview(long id,String reviewerNickname,String rating,String content,java.time.LocalDateTime createdAt) { }
    @Bean TargetPort teamTargets(ItemQueryPort items, UserDirectoryService users, OrderPort orders) {
        return (actor,type,id,orderId)->{
            if ("item".equals(type) && items.findStatus(id)==null
                    || "user".equals(type) && users.find(id)==null) {
                throw new BusinessException(404,"TARGET_NOT_FOUND","举报对象不存在");
            }
            if (!java.util.Set.of("item","user","order").contains(type)) throw BusinessException.invalid("举报对象类型不支持");
            Long related="order".equals(type)?Long.valueOf(id):orderId;
            if ("order".equals(type) && orderId!=null && orderId.longValue()!=id) throw BusinessException.invalid("关联订单与举报订单不一致");
            if (related!=null) {
                com.campusmarket.m06review.dto.OrderSnapshot o;
                try { o=orders.lock(related); }
                catch (BusinessException e) {
                    if ("order".equals(type) && "ORDER_NOT_FOUND".equals(e.code)) throw new BusinessException(404,"TARGET_NOT_FOUND","举报订单不存在");
                    throw e;
                }
                if (!o.involves(actor)) throw BusinessException.forbidden();
                if ("item".equals(type) && o.itemId()!=id || "user".equals(type) && (!o.involves(id) || actor==id)) throw BusinessException.invalid("关联订单与举报对象不匹配");
            }
        };
    }
}
