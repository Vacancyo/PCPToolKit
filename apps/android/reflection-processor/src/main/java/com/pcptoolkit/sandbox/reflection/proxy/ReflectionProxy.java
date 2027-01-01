package com.pcptoolkit.sandbox.reflection.proxy;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.TypeSpec;

import javax.lang.model.element.Modifier;

import com.pcptoolkit.sandbox.reflection.ReflectionInfo;
import com.pcptoolkit.sandbox.reflection.utils.ClassUtils;


public class ReflectionProxy {

    private static final ClassName REFLECTION = ClassName.get("com.pcptoolkit.sandbox.reflection", "SandboxReflection");
    private final ReflectionInfo reflection;

    private final ClassName contextInterface;
    private final ClassName staticInterface;
    private final String packageName;

    public ReflectionProxy(String packageName, ReflectionInfo reflection) {
        this.reflection = reflection;
        this.packageName = packageName;
        String finalClass = reflection.getClassName()
                .replace(packageName + ".", "")
                .replace(".", "");

        contextInterface = ClassName.get(ClassUtils.getPackage(finalClass), ClassUtils.getName(finalClass + "Context"));
        staticInterface = ClassName.get(ClassUtils.getPackage(finalClass), ClassUtils.getName(finalClass + "Static"));
    }

    public JavaFile generateJavaCode() {
        String finalClass = "Mirror" + reflection.getClassName()
                .replace(packageName + ".", "")
                .replace(".", "");

        
        TypeSpec reflection = TypeSpec.classBuilder(finalClass)
                .addModifiers(Modifier.PUBLIC)
                .addMethod(generaNotCallerMethod(true))
                .addMethod(generaNotCallerMethod(false))
                .addMethod(generaCallerMethod(true))
                .addMethod(generaCallerMethod(false))
                .addMethod(generaIsLoadMethod())
                .build();
        return JavaFile.builder(packageName, reflection).build();
    }

    private MethodSpec generaNotCallerMethod(boolean withException) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder("get" + (withException ? "WithException" : ""))
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(staticInterface);
        String statement = "return $T.create($T.class, null, $L)";
        builder.addStatement(statement,
                REFLECTION,
                staticInterface,
                withException
        );
        return builder.build();
    }

    private MethodSpec generaCallerMethod(boolean withException) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder("get" + (withException ? "WithException" : ""))
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addParameter(ClassName.get("java.lang", "Object"), "caller", Modifier.FINAL)
                .returns(contextInterface);

        String statement = "return $T.create($T.class, caller, $L)";
        builder.addStatement(statement,
                REFLECTION,
                contextInterface,
                withException
        );
        return builder.build();
    }

    private MethodSpec generaIsLoadMethod() {
        MethodSpec.Builder builder = MethodSpec.methodBuilder("getRealClass")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(ClassName.get(Class.class));

        String statement = "return com.pcptoolkit.sandbox.reflection.utils.ClassUtil.classReady($T.class)";
        builder.addStatement(statement,
                contextInterface
        );
        return builder.build();
    }
}
