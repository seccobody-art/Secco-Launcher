package com.secco.suite.core;

/** Minimal logging boundary so the core does not depend on Minecraft or a logging library. */
public interface SuiteLog {
    void info(String message);

    void warn(String message);

    void error(String message, Throwable error);
}
