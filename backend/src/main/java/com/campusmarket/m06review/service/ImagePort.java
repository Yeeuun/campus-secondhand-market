package com.campusmarket.m06review.service;


/** Implement using the shared upload Service, checking owner and usage=review. */
public interface ImagePort {
    void requireOwnedReviewImages(long ownerId, java.util.List<String> urls);
}
