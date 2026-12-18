package com.campusmarket.m01auth.mail;

/** Delivery only; authentication and code generation belong to AuthService. */
public interface MailSender {
    void sendVerificationCode(String recipient, String code);
}
