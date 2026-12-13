package dev.campusmarket.host;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;

/** Deliberately no component scan: tests ordinary dependency integration. */
@SpringBootConfiguration
@EnableAutoConfiguration
public class HostTestApplication {}
