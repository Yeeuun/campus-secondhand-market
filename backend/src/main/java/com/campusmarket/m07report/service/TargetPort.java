package com.campusmarket.m07report.service;


/** Validate target existence and order association via M01/M02/M04 Services. */
public interface TargetPort {
    void validate(long reporterId, String type, long targetId, Long orderId);
}
