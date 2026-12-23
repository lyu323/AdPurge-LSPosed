package io.github.libxposed.annotation;
import java.lang.annotation.*;
@Retention(RetentionPolicy.CLASS) @Target({ElementType.METHOD,ElementType.TYPE,ElementType.FIELD})
public @interface SinceApi { int value(); }
