package com.pcptoolkit.sandbox.compat.android;

import java.lang.reflect.Method;
import java.util.List;

import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorParceledListSlice;

public class ParceledListSliceCompat {

	public static boolean isReturnParceledListSlice(Method method) {
		return method != null && method.getReturnType() == MirrorParceledListSlice.getRealClass();
	}

	public static boolean isParceledListSlice(Object obj) {
		return obj != null && obj.getClass() == MirrorParceledListSlice.getRealClass();
	}

	public static Object create(List<?> list) {
		Object slice = MirrorParceledListSlice.get()._new(list);
		if (slice != null) {
			return slice;
		} else {
			slice = MirrorParceledListSlice.get()._new();
		}
		for (Object item : list) {
			MirrorParceledListSlice.get(slice).append(item);
		}
		MirrorParceledListSlice.get(slice).setLastSlice(true);
		return slice;
	}
}
