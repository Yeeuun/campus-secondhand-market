package com.campusmarket.m05message;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="M05_MYSQL_ACCEPTANCE",matches="true")
@SpringBootTest(properties={"spring.sql.init.mode=never","m01.mock-mail-enabled=true","m01.smtp.enabled=false",
        "m05.dev-items-enabled=false","m01.mock-mailbox-dir=./target/m05-mysql-mailbox"})
@ActiveProfiles("dev") @AutoConfigureMockMvc @Import(MessageAcceptance.Support.class)
class M05MySqlAcceptanceTest extends MessageAcceptance {
    @Override void validateDatabase() throws Exception {
        try(var connection=jdbc.getDataSource().getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("MySQL");
            assertThat(connection.getCatalog()).isEqualTo("campus_market");
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:mysql://127.0.0.1:3306/campus_market");
        }
    }
}
