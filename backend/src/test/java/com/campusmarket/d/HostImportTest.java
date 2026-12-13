package com.campusmarket.d;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/** A host with no component scan of D must still discover the module through Boot imports. */
@SpringBootTest(classes=dev.campusmarket.host.HostTestApplication.class) @ActiveProfiles("test")
class HostImportTest {
    @Autowired DController controller;
    @Autowired Ports.ReportQueue queue;
    @Test void ordinaryHostDiscoversDServicesThroughAutoConfiguration() {assertNotNull(controller);assertNotNull(queue);}
}
