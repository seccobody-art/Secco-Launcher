package com.secco.suite.fabric;

import com.secco.suite.core.SuiteLog;
import org.slf4j.Logger;

/** 1.21.11 adapter from the core logging interface to Minecraft's bundled SLF4J logger. */
public final class Slf4jSuiteLog implements SuiteLog {
    private final Logger logger;

    public Slf4jSuiteLog(Logger logger) {
        this.logger = logger;
    }

    @Override
    public void info(String message) {
        logger.info("[SeccoSuite] {}", message);
    }

    @Override
    public void warn(String message) {
        logger.warn("[SeccoSuite] {}", message);
    }

    @Override
    public void error(String message, Throwable error) {
        logger.error("[SeccoSuite] " + message, error);
    }
}
