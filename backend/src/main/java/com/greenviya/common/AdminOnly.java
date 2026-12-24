package com.greenviya.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Site administration. Administrators are named by account id in the ADMIN_USER_IDS setting. */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminOnly {
    /** A staff role that may also use this; empty means full administrators only. */
    String value() default "";
}
