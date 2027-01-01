package com.pcptoolkit.sandbox.framework.hook;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;

public class PkgMethodProxy extends MethodHook {

	String name;

	public PkgMethodProxy(String name) {
		this.name = name;
	}

	@Override
	protected String getMethodName() {
		return name;
	}

	@Override
	protected Object hook(Object who, Method method, Object[] args) throws Throwable {
		MethodParameterUtils.replaceFirstAppPkg(args);
		return method.invoke(who, args);
	}
}
