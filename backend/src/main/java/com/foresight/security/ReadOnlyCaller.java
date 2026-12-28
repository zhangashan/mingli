package com.foresight.security;

import java.lang.annotation.*;

/** Resolve the caller without extending the guest session (no DB writes). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface ReadOnlyCaller {}
