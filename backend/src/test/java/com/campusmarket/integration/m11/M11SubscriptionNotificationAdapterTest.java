package com.campusmarket.integration.m11;

import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M11 通知服务缺失时必须显式失败（503 使发布回滚），不能静默跳过通知。 */
class M11SubscriptionNotificationAdapterTest {

    @Test
    @DisplayName("未合入 M11 通知模块时调用批量通知抛出 DEPENDENCY_UNAVAILABLE")
    void missingNotificationServiceFailsLoudly() {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.refresh();
            M11SubscriptionNotificationAdapter adapter = new M11SubscriptionNotificationAdapter(context);

            BizException error = assertThrows(BizException.class,
                    () -> adapter.notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L)));

            assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE, error.getErrorCode());
        }
    }
}