package androidx.annotation;
import java.lang.annotation.*;
@Retention(RetentionPolicy.CLASS) @Target({ElementType.METHOD,ElementType.PARAMETER,ElementType.FIELD,ElementType.TYPE,ElementType.ANNOTATION_TYPE})
public @interface NonNull { int value() default 0; }
