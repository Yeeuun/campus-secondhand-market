package com.campusmarket.m01auth.mail;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Only authentication-code delivery; no arbitrary subject/body/recipient API. */
public final class SmtpMailSender implements MailSender {
    private final JavaMailSender sender;
    private final CampusEmailPolicy policy;
    private final String from;
    public SmtpMailSender(JavaMailSender sender, CampusEmailPolicy policy, String from) {
        try {
            InternetAddress address=new InternetAddress(from,true);
            address.validate();
            if(!address.getAddress().equals(from) || from.indexOf('\r')>=0 || from.indexOf('\n')>=0) throw new AddressException();
        } catch (AddressException | NullPointerException failure) { throw new IllegalArgumentException("Invalid SMTP From address"); }
        this.sender=sender; this.policy=policy; this.from=from;
    }
    @Override public void sendVerificationCode(String recipient,String code) {
        if(!policy.allows(recipient) || code==null || !code.matches("[0-9]{6}")) {
            throw new IllegalArgumentException("Campus recipient and six-digit code required");
        }
        SimpleMailMessage message=new SimpleMailMessage();
        message.setFrom(from); message.setTo(recipient);
        message.setSubject("【校园集市】登录验证码");
        message.setText("你好！\n\n你正在登录校园集市，你的登录验证码为："+code+"。\n\n验证码10分钟内有效，请勿向他人泄露。\n\n如非本人操作，请忽略本邮件。\n\n校园集市");
        try { sender.send(message); }
        catch(MailException failure) { throw new MailDeliveryException("SMTP mail delivery unavailable",failure); }
    }
}
