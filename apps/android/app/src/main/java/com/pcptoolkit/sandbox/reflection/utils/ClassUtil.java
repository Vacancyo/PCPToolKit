package com.pcptoolkit.sandbox.reflection.utils;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClass;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassNameNotProcess;


public class ClassUtil {
    public static Class<?> classReady(Class<?> clazz) {
        MirrorClassNameNotProcess bClassNameNotProcess = clazz.getAnnotation(MirrorClassNameNotProcess.class);
        if (bClassNameNotProcess != null) {
            return classReady(bClassNameNotProcess.value());
        }
        MirrorClass annotation = clazz.getAnnotation(MirrorClass.class);
        if (annotation != null) {
            return annotation.value();
        }
        MirrorClassName bClassName = clazz.getAnnotation(MirrorClassName.class);
        if (bClassName != null) {
            return classReady(bClassName.value());
        }
        return null;
    }

    private static Class<?> classReady(String clazz) {
        try {
            return Class.forName(clazz);
        } catch (ClassNotFoundException ignored) {
        }
        return null;
    }
}
