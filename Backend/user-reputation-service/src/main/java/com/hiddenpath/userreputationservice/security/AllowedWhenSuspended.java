package com.hiddenpath.userreputationservice.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A write that {@link ActiveAccountInterceptor} leaves open to SUSPENDED users (never to BANNED ones). */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AllowedWhenSuspended {}
