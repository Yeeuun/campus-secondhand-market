package com.campusmarket.m02item.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 商品详情。卖家资料来自 A、评价来自 D，未提供实现时对应字段降级为空。 */
public class ItemDetailVO {

    private Long id;
    private Long sellerId;
    private Long categoryId;
    private String categoryName;
    private String title;
    private BigDecimal price;
    /** 成色码 1~4 */
    private Integer condition;
    private String description;
    private String status;
    private String auditStatus;
    private String offShelfSource;
    private String rejectReason;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt;
    private List<String> images;
    private SellerVO seller;
    private boolean favorited;
    private List<ItemReviewVO> reviews;
    private boolean reviewsAvailable;
    /**
     * 是否为「基础详情」。V1.4 FR-P1-05-04：卖家自主下架后，原会话参与者只能看到
     * 标题、价格、成色、封面、状态与下架提示；描述、卖家资料、其余图片、评价与收藏入口均隐去。
     */
    private boolean restricted;

    /** 卖家公开资料（A 模块提供）。 */
    public record SellerVO(Long userId, String nickname, String avatarUrl) {
    }

    /** 商品已买评价（D 模块提供）。 */
    public record ItemReviewVO(
            String reviewerNickname,
            String level,
            String content,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
            Boolean autoDefault,
            List<String> images) {
        public ItemReviewVO { images = images == null ? List.of() : List.copyOf(images); }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSellerId() {
        return sellerId;
    }

    public void setSellerId(Long sellerId) {
        this.sellerId = sellerId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Integer getCondition() {
        return condition;
    }

    public void setCondition(Integer condition) {
        this.condition = condition;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAuditStatus() {
        return auditStatus;
    }

    public void setAuditStatus(String auditStatus) {
        this.auditStatus = auditStatus;
    }

    public String getOffShelfSource() {
        return offShelfSource;
    }

    public void setOffShelfSource(String offShelfSource) {
        this.offShelfSource = offShelfSource;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<String> getImages() {
        return images;
    }

    public void setImages(List<String> images) {
        this.images = images;
    }

    public SellerVO getSeller() {
        return seller;
    }

    public void setSeller(SellerVO seller) {
        this.seller = seller;
    }

    public boolean isFavorited() {
        return favorited;
    }

    public void setFavorited(boolean favorited) {
        this.favorited = favorited;
    }

    public List<ItemReviewVO> getReviews() {
        return reviews;
    }

    public void setReviews(List<ItemReviewVO> reviews) {
        this.reviews = reviews;
    }

    public boolean isReviewsAvailable() {
        return reviewsAvailable;
    }

    public void setReviewsAvailable(boolean reviewsAvailable) {
        this.reviewsAvailable = reviewsAvailable;
    }

    public boolean isRestricted() {
        return restricted;
    }

    public void setRestricted(boolean restricted) {
        this.restricted = restricted;
    }
}
