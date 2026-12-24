package com.campusmarket.m07report.service;


/** M08 invokes after admin authorization, inside its audit/penalty transaction. */
public interface ReportQueue {
    java.util.List<com.campusmarket.m07report.entity.Report> all();
    com.campusmarket.m07report.entity.Report find(long reportId);
    com.campusmarket.m07report.entity.Report lock(long reportId);
    com.campusmarket.integration.abcd.support.Page<com.campusmarket.m07report.entity.Report> pending(String status, int page, int pageSize);
    com.campusmarket.m07report.entity.Report resolve(long reportId, String status, String resolution);
}
