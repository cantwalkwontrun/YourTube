package com.liskovsoft.googlecommon.common.converters.querystring;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Selects query string conversion for the annotated API interface. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE})
public @interface WithQueryString {
}
