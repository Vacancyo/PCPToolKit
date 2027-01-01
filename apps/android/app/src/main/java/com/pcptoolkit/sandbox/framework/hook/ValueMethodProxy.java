package com.pcptoolkit.sandbox.framework.hook;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.framework.hook.MethodHook;

public class ValueMethodProxy extends MethodHook {

	Object value;
	String name;

	public ValueMethodProxy(String name, Object value) {
		this.value = value;
		this.name = name;
	}

	@Override
	protected String getMethodName() {
		return name;
	}

	@Override
	protected Object hook(Object who, Method method, Object[] args) throws Throwable {
		return value;
	}
}
