package com.pcptoolkit.sandbox.reflection.proxy;

import com.squareup.javapoet.AnnotationSpec;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterSpec;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.lang.model.element.Modifier;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;

import com.pcptoolkit.sandbox.reflection.ReflectionInterfaceInfo;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructorNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldCheckNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldSetNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethodCheckNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClass;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassNameNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;


public class ReflectionInterfaceProxy {

    private final List<ReflectionInterfaceInfo> reflections = new ArrayList<>();
    
    private final String className;
    
    private final String packageName;
    
    private final String origClassName;
    private Map<String, String> realMaps;

    public ReflectionInterfaceProxy(String packageName, String className, String origClassName) {
        this.packageName = packageName;
        this.className = className;
        this.origClassName = origClassName;
    }

    public JavaFile generateInterfaceCode() {
        String finalClass = className
                .replace(packageName + ".", "")
                .replace(".", "");
        AnnotationSpec annotationSpec = AnnotationSpec.builder(MirrorClassNameNotProcess.class)
                .addMember("value","$S", realMaps.get(origClassName))
                .build();

        
        TypeSpec.Builder interfaceBuilder = TypeSpec.interfaceBuilder(finalClass)
                .addAnnotation(annotationSpec)
                .addModifiers(Modifier.PUBLIC);

        for (ReflectionInterfaceInfo reflection : reflections) {
            MethodSpec.Builder method = MethodSpec.methodBuilder(reflection.getExecutableElement().getSimpleName().toString())
                    .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT);

            List<ParameterSpec> parameterSpecs = new ArrayList<>();
            for (VariableElement typeParameter : reflection.getExecutableElement().getParameters()) {
                ParameterSpec.Builder builder = ParameterSpec.builder(ClassName.get(typeParameter.asType()), typeParameter.getSimpleName().toString());
                if (typeParameter.getAnnotation(MirrorParamClassName.class) != null) {
                    MirrorParamClassName annotation = typeParameter.getAnnotation(MirrorParamClassName.class);
                    builder.addAnnotation(AnnotationSpec.get(annotation));
                }
                if (typeParameter.getAnnotation(MirrorParamClass.class) != null) {
                    MirrorParamClass annotation = typeParameter.getAnnotation(MirrorParamClass.class);
                    String annotationValue = getClass(annotation).toString();
                    Class<?> aClass = parseBaseClass(annotationValue);
                    if (aClass != null) {
                        builder.addAnnotation(AnnotationSpec.builder(MirrorParamClass.class)
                                .addMember("value", "$T.class", aClass).build());
                    } else {
                        builder.addAnnotation(AnnotationSpec.builder(MirrorParamClass.class)
                                .addMember("value", annotationValue + ".class").build());
                    }
                }

                ParameterSpec build = builder.build();
                parameterSpecs.add(build);
                method.addParameter(build);
            }
            TypeName typeName = TypeName.get(reflection.getExecutableElement().getReturnType());
            method.returns(typeName.box());
            if (reflection.isField()) {
                method.addAnnotation(AnnotationSpec.builder(MirrorFieldNotProcess.class).build());
                
                interfaceBuilder.addMethod(generateFieldSet(reflection));
                
                interfaceBuilder.addMethod(generateFieldCheck(reflection));
            } else {
                MirrorConstructor annotation = reflection.getExecutableElement().getAnnotation(MirrorConstructor.class);
                if (annotation != null) {
                    method.addAnnotation(AnnotationSpec.builder(MirrorConstructorNotProcess.class).build());
                } else {
                    
                    interfaceBuilder.addMethod(generateMethodCheck(reflection, parameterSpecs));
                }
            }
            interfaceBuilder.addMethod(method.build());
        }
        return JavaFile.builder(packageName, interfaceBuilder.build()).build();
    }

    private MethodSpec generateFieldSet(ReflectionInterfaceInfo reflection) {
        MethodSpec.Builder method = MethodSpec.methodBuilder("_set_" + reflection.getExecutableElement().getSimpleName().toString())
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addParameter(ClassName.get("java.lang", "Object"), "value", Modifier.FINAL)
                .addAnnotation(AnnotationSpec.builder(MirrorFieldSetNotProcess.class).build());
        return method.build();
    }

    private MethodSpec generateFieldCheck(ReflectionInterfaceInfo reflection) {
        MethodSpec.Builder method = MethodSpec.methodBuilder("_check_" + reflection.getExecutableElement().getSimpleName().toString())
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addAnnotation(AnnotationSpec.builder(MirrorFieldCheckNotProcess.class).build())
                .returns(Field.class);
        return method.build();
    }

    private MethodSpec generateMethodCheck(ReflectionInterfaceInfo reflection, List<ParameterSpec> parameterSpecs) {
        MethodSpec.Builder method = MethodSpec.methodBuilder("_check_" + reflection.getExecutableElement().getSimpleName().toString())
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addAnnotation(AnnotationSpec.builder(MirrorMethodCheckNotProcess.class).build())
                .returns(Method.class);
        for (ParameterSpec parameterSpec : parameterSpecs) {
            method.addParameter(parameterSpec);
        }
        return method.build();
    }

    public void add(ReflectionInterfaceInfo interfaceInfo) {
        reflections.add(interfaceInfo);
    }

    public void setRealMap(Map<String, String> realMaps) {
        this.realMaps = realMaps;
    }

    private static TypeMirror getClass(MirrorParamClass annotation) {
        try {
            annotation.value(); 
        } catch (MirroredTypeException mte) {
            return mte.getTypeMirror();
        }
        return null; 
    }

    private static Class<?> parseBaseClass(String className) {
        switch (className) {
            case "int":
                return int.class;
            case "byte":
                return byte.class;
            case "short":
                return short.class;
            case "long":
                return long.class;
            case "float":
                return float.class;
            case "double":
                return double.class;
            case "boolean":
                return boolean.class;
            case "char":
                return char.class;
            case "int[]":
                return int[].class;
            case "byte[]":
                return byte[].class;
            case "short[]":
                return short[].class;
            case "long[]":
                return long[].class;
            case "float[]":
                return float[].class;
            case "double[]":
                return double[].class;
            case "boolean[]":
                return boolean[].class;
            case "char[]":
                return char[].class;
        }
        return null;
    }
}
