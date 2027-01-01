package com.liskovsoft.googlecommon.common.converters.gson;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requests Gson conversion for the annotated API interface. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE})
public @interface WithGson {
}
