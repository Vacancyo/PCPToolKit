package com.pcptoolkit.sandbox.reflection;

import com.google.auto.service.AutoService;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClass;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.proxy.ReflectionInterfaceProxy;
import com.pcptoolkit.sandbox.reflection.proxy.ReflectionProxy;


@AutoService(Processor.class)
public class SandboxReflectionProcessor extends AbstractProcessor {

    private Map<String, ReflectionProxy> mReflectionProxies;
    private Map<String, ReflectionInterfaceProxy> mReflectionInterfaceProxies;
    private Map<String, String> mRealMaps = new HashMap<>();

    private Messager mMessager;
    private Elements mElementUtils; 
    private Filer mFiler;

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        mMessager = processingEnv.getMessager();
        mElementUtils = processingEnv.getElementUtils();
        mFiler = processingEnv.getFiler();
        mReflectionProxies = new Hashtable<>();
        mReflectionInterfaceProxies = new Hashtable<>();
        mRealMaps = new Hashtable<>();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        HashSet<String> supportTypes = new LinkedHashSet<>();
        supportTypes.add(MirrorClass.class.getCanonicalName());
        supportTypes.add(MirrorClassName.class.getCanonicalName());

        supportTypes.add(MirrorField.class.getCanonicalName());
        supportTypes.add(MirrorStaticField.class.getCanonicalName());

        supportTypes.add(MirrorMethod.class.getCanonicalName());
        supportTypes.add(MirrorStaticMethod.class.getCanonicalName());

        supportTypes.add(MirrorConstructor.class.getCanonicalName());
        return supportTypes;
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.RELEASE_11;
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        mReflectionProxies.clear();
        mReflectionInterfaceProxies.clear();
        mRealMaps.clear();

        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorClassName.class)) {
            MirrorClassName annotation = element.getAnnotation(MirrorClassName.class);
            doProcess(element, annotation.value());
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorClass.class)) {
            MirrorClass annotation = element.getAnnotation(MirrorClass.class);
            String aClass = getClass(annotation).toString();
            doProcess(element, aClass);
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorStaticMethod.class)) {
            doInterfaceProcess(element, true, false);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorMethod.class)) {
            doInterfaceProcess(element, false, false);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorStaticField.class)) {
            doInterfaceProcess(element, true, true);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorField.class)) {
            doInterfaceProcess(element, false, true);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(MirrorConstructor.class)) {
            doInterfaceProcess(element, true, false);
        }

        for (ReflectionInterfaceProxy value : mReflectionInterfaceProxies.values()) {
            try {
                value.setRealMap(mRealMaps);
                value.generateInterfaceCode().writeTo(mFiler);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        for (ReflectionProxy value : mReflectionProxies.values()) {
            try {
                value.generateJavaCode().writeTo(mFiler);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return true;
    }

    private void doInterfaceProcess(Element element, boolean isStatic, boolean isField) {
        String className = element.getEnclosingElement().asType().toString();
        ExecutableElement executableElement = (ExecutableElement) element;
        String packageName = mElementUtils.getPackageOf(executableElement).getQualifiedName().toString();

        ReflectionInterfaceInfo interfaceInfo = new ReflectionInterfaceInfo();
        interfaceInfo.setExecutableElement(executableElement);
        interfaceInfo.setField(isField);

        ReflectionInterfaceProxy reflectionInterfaceProxy = getReflectionInterfaceProxy(packageName,
                className + (isStatic ? "Static" : "Context"),
                className);
        reflectionInterfaceProxy.add(interfaceInfo);
    }

    private void doProcess(Element element, String realClassName) {
        String packageName = mElementUtils.getPackageOf(element).getQualifiedName().toString();
        String className = element.asType().toString();
        ReflectionInfo info = new ReflectionInfo();
        info.setRealClass(realClassName);
        info.setClassName(className);

        getReflectionProxy(packageName, className, info);

        
        getReflectionInterfaceProxy(packageName, className + "Context",
                className);
        getReflectionInterfaceProxy(packageName, className + "Static",
                className);
        mRealMaps.put(className, realClassName);
    }

    private static TypeMirror getClass(MirrorClass annotation) {
        try {
            annotation.value(); 
        } catch (MirroredTypeException mte) {
            return mte.getTypeMirror();
        }
        return null; 
    }

    public ReflectionProxy getReflectionProxy(String packageName, String className, ReflectionInfo info) {
        ReflectionProxy reflectionProxy = mReflectionProxies.get(className);
        if (reflectionProxy == null) {
            reflectionProxy = new ReflectionProxy(packageName, info);
            mReflectionProxies.put(className, reflectionProxy);
        }
        return reflectionProxy;
    }

    public ReflectionInterfaceProxy getReflectionInterfaceProxy(String packageName, String className, String origClassName) {
        ReflectionInterfaceProxy reflectionProxy = mReflectionInterfaceProxies.get(className);
        if (reflectionProxy == null) {
            reflectionProxy = new ReflectionInterfaceProxy(packageName, className, origClassName);
            mReflectionInterfaceProxies.put(className, reflectionProxy);
        }
        return reflectionProxy;
    }
}
