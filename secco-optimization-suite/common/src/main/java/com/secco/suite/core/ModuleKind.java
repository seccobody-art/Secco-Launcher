package com.secco.suite.core;

/** Infrastructure modules always observe safely. Optimization modules need conflict checks. */
public enum ModuleKind {
    INFRASTRUCTURE,
    OPTIMIZATION
}
