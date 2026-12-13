package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.config.M01Properties;
import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.mail.*;
import com.campusmarket.m01auth.repository.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuthService {
    private final CampusEmailPolicy policy;
    private final VerificationCodeRepository codes;
    private final AccountRepository accounts;
    private final MailSender mail;
    private final Clock clock;
    private final SecureRandom random;
    private final byte[] secret;
    private final TransactionTemplate tx;
    public AuthService(CampusEmailPolicy policy, VerificationCodeRepository codes, AccountRepository accounts,
                       MailSender mail, Clock clock, SecureRandom random, M01Properties properties, PlatformTransactionManager manager) {
        this.policy=policy; this.codes=codes; this.accounts=accounts; this.mail=mail; this.clock=clock; this.random=random;
        this.secret=properties.verificationSecret().getBytes(StandardCharsets.UTF_8);
        this.tx=new TransactionTemplate(manager);
        this.tx.setTimeout(15);
    }
    public String canonicalEmail(String email) {
        if (!policy.allows(email)) throw new M01Exception(400,"EMAIL_NOT_ALLOWED","仅支持本校校园邮箱登录");
        int at=email.indexOf('@');
        return email.substring(0,at+1)+email.substring(at+1).toLowerCase(Locale.ROOT);
    }
    public void sendCode(String input) {
        String email=canonicalEmail(input);
        tx.executeWithoutResult(status -> {
            var state=codes.lock(email);
            var now=clock.instant();
            if (state.sentAt()!=null && now.isBefore(state.sentAt().plusSeconds(60))) {
                throw new M01Exception(429,"CODE_COOLDOWN","请在发送间隔六十秒后重试");
            }
            String code=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
            codes.issue(email,digest(email,code),now);
            // MVP: delivery inside the serialized, bounded transaction; failure rolls issuance back.
            mail.sendVerificationCode(email,code);
        });
    }
    private record LoginResult(Account account, M01Exception failure) { }
    public Account login(String input, String code) {
        String email=canonicalEmail(input);
        if (code==null || !code.matches("[0-9]{6}")) throw M01Exception.invalid("验证码必须为六位数字");
        LoginResult result=tx.execute(status -> {
            var state=codes.lock(email);
            var now=clock.instant();
            if (state.consumed() || state.digest()==null) return failed("CODE_INVALID","验证码无效或已使用");
            if (!now.isBefore(state.expiresAt())) return failed("CODE_EXPIRED","验证码已过期，请重新获取");
            if (state.failures()>=5) return failed("CODE_ATTEMPTS_EXCEEDED","错误次数已达上限，请重新获取");
            if (!MessageDigest.isEqual(state.digest().getBytes(StandardCharsets.US_ASCII),digest(email,code).getBytes(StandardCharsets.US_ASCII))) {
                codes.failed(email);
                return state.failures()+1>=5 ? failed("CODE_ATTEMPTS_EXCEEDED","错误次数已达上限，请重新获取") : failed("CODE_INVALID","验证码错误");
            }
            Account account=accounts.lockByEmail(email).orElseGet(() -> accounts.create(email,now));
            if (!"active".equals(account.status())) return new LoginResult(null,new M01Exception(403,"ACCOUNT_BANNED","账号已被封禁"));
            codes.consume(email);
            return new LoginResult(account,null);
        });
        // Throw only AFTER commit: failed-attempt counters must not roll back with an API error.
        if (result.failure()!=null) throw result.failure();
        return result.account();
    }
    private LoginResult failed(String code, String message) { return new LoginResult(null,new M01Exception(400,code,message)); }
    private String digest(String email,String code) {
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret,"HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((email+"\0"+code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) { throw new IllegalStateException("HMAC unavailable",failure); }
    }
}
