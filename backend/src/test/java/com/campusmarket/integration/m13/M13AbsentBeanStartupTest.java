package com.campusmarket.integration.m13;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmarket.CampusMarketApplication;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.SpringApplication;

/**
 * 正式集成环境缺少 M13（BlockService）Bean 时的启动行为。
 *
 * <p>B 侧（M02 推荐/相关推荐、M03 订阅匹配、M11 求购撮合）用 {@code ObjectProvider} 做了“未装配放行”，
 * 但同仓的 M04 订单拉黑适配、M05 会话、M11 个人通知是构造器硬依赖 {@code BlockService}。
 * 本测试把 {@code blockService} 的 Bean 定义移除后启动完整应用，锁定“缺 M13 即启动失败”的事实，
 * 也就是正式集成环境天然 fail-closed，而不是静默按“无拉黑数据”放行。</p>
 */
class M13AbsentBeanStartupTest {

    @Test
    void fullApplicationFailsToStartWhenM13BlockServiceBeanIsAbsent() {
        SpringApplication application = new SpringApplication(CampusMarketApplication.class);
        application.setAdditionalProfiles("test", "demo");
        application.setDefaultProperties(Map.of(
                "spring.datasource.url", "jdbc:h2:mem:m13-absent-startup;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "m04.order.enabled", "true",
                "m04.order.auto-complete.initial-delay-ms", "3600000"));
        // 模拟部署时整块 M13 未装配：移除 BlockService 的 Bean 定义，其余模块保持原样
        application.addInitializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
            BeanDefinitionRegistry registry = (BeanDefinitionRegistry) beanFactory;
            if (registry.containsBeanDefinition("blockService")) {
                registry.removeBeanDefinition("blockService");
            }
        }));

        assertThatThrownBy(application::run)
                .satisfies(throwable -> assertThat(rootCause(throwable))
                        .isInstanceOf(NoSuchBeanDefinitionException.class))
                .rootCause()
                .hasMessageContaining("com.campusmarket.m13block.service.BlockService");
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }
}