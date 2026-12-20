package com.campusmarket.integration.m11;

import com.campusmarket.m02item.service.SubscriptionNotificationPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * B 发布流程与 A（M11）通知服务之间的适配器。
 *
 * <p>A 侧最终类为 {@code com.campusmarket.m11notification.service.NotificationService}，
 * 批量接口 {@code int notifySubscriptionMatches(long, long, String, List<Long>)}。
 * 该模块合入当前分支前按类名解析 Spring Bean，类或 Bean 缺失时抛出 503 使发布事务回滚，
 * 绝不静默跳过通知；A 的最终 commit 合入后可直接替换为构造器注入。</p>
 */
@Component
public class M11SubscriptionNotificationAdapter implements SubscriptionNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(M11SubscriptionNotificationAdapter.class);
    private static final String SERVICE_CLASS = "com.campusmarket.m11notification.service.NotificationService";
    private static final String METHOD_NAME = "notifySubscriptionMatches";

    private final ApplicationContext context;
    private volatile Resolved resolved;

    public M11SubscriptionNotificationAdapter(ApplicationContext context) {
        this.context = context;
    }

    @Override
    public int notifySubscriptionMatches(long sellerId, long itemId, String itemTitle, List<Long> recipientIds) {
        Resolved target = resolve();
        List<Long> recipients = recipientIds == null ? List.of() : List.copyOf(recipientIds);
        try {
            Object result = target.method().invoke(target.bean(), sellerId, itemId, itemTitle, recipients);
            return result instanceof Number number ? number.intValue() : 0;
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            log.error("M11 通知服务调用异常: itemId={}", itemId, cause);
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务调用失败，请稍后重试");
        } catch (ReflectiveOperationException | IllegalArgumentException failure) {
            log.error("M11 通知服务接口不匹配: itemId={}", itemId, failure);
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务不可用，请稍后重试");
        }
    }

    private Resolved resolve() {
        Resolved current = resolved;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (resolved != null) {
                return resolved;
            }
            Class<?> serviceType = null;
            Object bean = null;
            try {
                serviceType = Class.forName(SERVICE_CLASS);
            } catch (ClassNotFoundException missingModule) {
                // 类路径尚未合入时按 Spring 默认 Bean 名兜底，仍不允许缺失时静默跳过
                try {
                    bean = context.getBean("notificationService");
                    serviceType = bean.getClass();
                } catch (NoSuchBeanDefinitionException alsoMissing) {
                    log.error("未找到 M11 通知服务类 {}，无法写入订阅匹配通知", SERVICE_CLASS);
                    throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务不可用，请稍后重试");
                }
            }
            if (bean == null && serviceType != null) {
                bean = context.getBeanProvider(serviceType).getIfAvailable();
            }
            if (bean == null) {
                log.error("Spring 容器中不存在 M11 通知服务 Bean {}", SERVICE_CLASS);
                throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务不可用，请稍后重试");
            }
            Method method;
            try {
                method = serviceType.getMethod(METHOD_NAME,
                        long.class, long.class, String.class, List.class);
            } catch (NoSuchMethodException mismatch) {
                log.error("M11 通知服务缺少批量接口 {}: {}", METHOD_NAME, mismatch.getMessage());
                throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务接口不匹配，请稍后重试");
            }
            resolved = new Resolved(bean, method);
            return resolved;
        }
    }

    private record Resolved(Object bean, Method method) {
    }
}