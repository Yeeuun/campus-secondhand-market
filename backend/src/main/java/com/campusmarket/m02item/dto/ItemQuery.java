package com.campusmarket.m02item.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商品检索条件，同时用于 GET /items、GET /items/mine、GET /items/by-seller。
 * 关键词长度按 BR-P1-03-02 截断到 50 字。
 */
public class ItemQuery {

    private String keyword;
    private Long categoryId;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    /** 成色码 1~4，多选 */
    private List<Integer> conditions;
    private Long sellerId;
    private String status;
    private int page = 1;
    private int pageSize = 12;

    public int getOffset() {
        return (page - 1) * pageSize;
    }

    /** 归一化分页参数与关键词长度。 */
    public void normalize() {
        if (page < 1) {
            page = 1;
        }
        if (pageSize < 1) {
            pageSize = 12;
        }
        if (pageSize > 50) {
            pageSize = 50;
        }
        if (keyword != null && keyword.length() > 50) {
            keyword = keyword.substring(0, 50);
        }
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public List<Integer> getConditions() {
        return conditions;
    }

    public void setConditions(List<Integer> conditions) {
        this.conditions = conditions;
    }

    public Long getSellerId() {
        return sellerId;
    }

    public void setSellerId(Long sellerId) {
        this.sellerId = sellerId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }
}
