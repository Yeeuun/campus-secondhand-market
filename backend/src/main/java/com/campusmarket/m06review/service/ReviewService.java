package com.campusmarket.m06review.service;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.integration.abcd.support.Validation;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m06review.entity.Review;
import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m06review.dto.Eligibility;
import com.campusmarket.m06review.repository.JdbcReviewRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class ReviewService {
    private final OrderPort orders;
    private final ImagePort images;
    private final JdbcReviewRepository reviews;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;
    public ReviewService(OrderPort orders,ImagePort images,JdbcReviewRepository reviews,Clock clock,org.springframework.context.ApplicationEventPublisher events) {this.orders=orders;this.images=images;this.reviews=reviews;this.clock=clock.withZone(java.time.ZoneId.of("Asia/Shanghai"));this.events=events;}
    @Transactional
    public Review submit(long actor,ReviewInput input) {
        var order=orders.lock(Validation.id(input.orderId()));
        if(!order.involves(actor)) throw BusinessException.forbidden();
        if(!"completed".equals(order.status()) || order.completedAt()==null) throw BusinessException.conflict("ORDER_STATE_CONFLICT","订单完成后才可评价");
        if(reviews.find(order.id(),actor)!=null) throw BusinessException.conflict("REVIEW_EXISTS","该订单已评价，不可修改或追评");
        var now=LocalDateTime.now(clock);
        if(!now.isBefore(order.completedAt().plusDays(7))) throw BusinessException.conflict("REVIEW_EXPIRED","已超过7天评价期限");
        if(input.level()==null || !Set.of("good","medium","bad").contains(input.level())) throw BusinessException.invalid("请选择好评、中评或差评");
        String content=Validation.text(input.content(),200);
        List<String> urls=input.images()==null?List.of():input.images();
        if(urls.size()>3 || urls.stream().anyMatch(u->u==null || !u.matches("/uploads/(\\d{6}/)?[A-Za-z0-9_-]+\\.(jpg|jpeg|png)"))) throw BusinessException.invalid("评价最多3张有效返图");
        if(urls.stream().distinct().count()!=urls.size()) throw BusinessException.invalid("返图不可重复");
        if(!urls.isEmpty()) images.requireOwnedReviewImages(actor,urls);
        var review=reviews.insert(order.id(),order.itemId(),actor,order.recipient(actor),input.level(),content,urls,false,now);
        events.publishEvent(review);
        return review;
    }
    @Transactional
    public Eligibility eligibility(long actor,long orderId) {
        var order=orders.lock(Validation.id(orderId));
        if(!order.involves(actor)) throw BusinessException.forbidden();
        var prior=reviews.find(orderId,actor);
        var deadline=order.completedAt()==null?null:order.completedAt().plusDays(7);
        String reason=prior!=null?"REVIEW_EXISTS":!"completed".equals(order.status()) || deadline==null?"ORDER_NOT_COMPLETED":!LocalDateTime.now(clock).isBefore(deadline)?"REVIEW_EXPIRED":"AVAILABLE";
        return new Eligibility(orderId,"AVAILABLE".equals(reason),reason,deadline,prior);
    }
    public Page<Review> list(Long itemId, Long userId, int page, int size) {
        int offset=Validation.offset(page,size);
        if((itemId==null)==(userId==null)) throw BusinessException.invalid("itemId 与 userId 必须且只能提供一个");
        Validation.id(itemId!=null?itemId:userId);
        return reviews.list(itemId,userId,size,offset);
    }
    @Transactional
    public int fillOverdue(long orderId) {
        var order=orders.lock(orderId);
        var now=LocalDateTime.now(clock);
        if(!"completed".equals(order.status()) || order.completedAt()==null || now.isBefore(order.completedAt().plusDays(7))) return 0;
        int count=0;
        for(long author:new long[]{order.buyerId(),order.sellerId()}) if(reviews.find(orderId,author)==null) {
            var review=reviews.insert(order.id(),order.itemId(),author,order.recipient(author),"good","",List.of(),true,now);
            events.publishEvent(review); count++;
        }
        return count;
    }
}
