package com.campusmarket.m01auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Single-instance fixed window, counts attempts including failures. No forwarded-header trust. */
@Service
public class CodeSourceLimiter {
    private record Window(Instant expiresAt,int count) { }
    private final Map<String,Window> windows=new HashMap<>();
    private final Clock clock;
    private final int limit;
    public CodeSourceLimiter(Clock clock,@Value("${m01.code-source-limit:5}") int limit) {
        if(limit<1) throw new IllegalArgumentException("Code source limit must be positive");
        this.clock=clock; this.limit=limit;
    }
    public synchronized void acquire(String source) {
        Instant now=clock.instant();
        windows.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));
        Window window=windows.get(source);
        if(window==null) {
            if(windows.size()>=10000) throw rejected();
            window=new Window(now.plusSeconds(600),0);
        }
        if(window.count()>=limit) throw rejected();
        windows.put(source,new Window(window.expiresAt(),window.count()+1));
    }
    private M01Exception rejected() { return new M01Exception(429,"CODE_SOURCE_LIMIT","当前来源请求过于频繁，请稍后重试"); }
}
