package com.campusmarket.m05message.service;

/** Order lifecycle events that may be announced in the M05 conversation. */
public enum OrderNoticeEventType {
    ORDER_CREATED, ORDER_ACCEPTED, ORDER_REJECTED, BUYER_CANCELLED, SELLER_CANCELLED,
    OTHER_REQUEST_CLOSED, ITEM_OFF_SHELF_CLOSED, ORDER_PARTY_CONFIRMED,
    ORDER_COMPLETED, ORDER_AUTO_COMPLETED, ADMIN_CANCELLED, ACCOUNT_BANNED_CANCELLED
}
