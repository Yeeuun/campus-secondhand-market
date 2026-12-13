package com.campusmarket.d;

final class Validation {
    private Validation() {}
    static String text(String value, int max) {
        if (value == null) return "";
        if (value.codePointCount(0,value.length()) > max) throw BusinessException.invalid("文字不能超过"+max+"字");
        return value.trim();
    }
    static long id(Long id) { if(id==null || id<=0) throw BusinessException.invalid("对象 ID 必须为正整数"); return id; }
    static int offset(int page,int size) {
        if(page<1 || page>1000000 || size<1 || size>100) throw BusinessException.invalid("page 从1开始，pageSize 为1至100");
        return (page-1)*size;
    }
}
