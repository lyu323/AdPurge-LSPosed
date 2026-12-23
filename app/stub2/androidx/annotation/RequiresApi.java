package androidx.annotation;
import java.lang.annotation.*;
@Retention(RetentionPolicy.CLASS) @Target({ElementType.METHOD,ElementType.PARAMETER,ElementType.FIELD,ElementType.TYPE,ElementType.ANNOTATION_TYPE})
public @interface RequiresApi { int value() default 0; }
