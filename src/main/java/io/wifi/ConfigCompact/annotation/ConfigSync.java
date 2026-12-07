// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.ConfigCompact.annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
@Target({ElementType.FIELD})
@Retention(RetentionPolicy.RUNTIME)
public @interface ConfigSync { boolean shouldSync() default true; }
