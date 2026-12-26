package com.campusmarket.m10audit;

import java.util.List;

interface AuditModel {
    record Result(String riskLevel, String riskPoints, String summary, String suggestion) {}

    Result inspect(AiAuditIntake.Target target, String text, List<String> images) throws InterruptedException;
}
