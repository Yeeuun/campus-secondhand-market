package com.campusmarket.m05message.entity;

import java.time.Instant;
public record Conversation(long id,long itemId,long buyerId,long sellerId,String itemTitle,
                           long buyerReadId,long sellerReadId,Instant lastMessageAt) {}
