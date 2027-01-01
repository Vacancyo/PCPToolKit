package com.pcptoolkit.sandbox.utils;

import java.util.Arrays;

public class ArrayUtils {

	public static <T> T[] trimToSize(T[] array, int size) {
		if (array == null || size <= 0) return null;
		if (array.length == size) return array;
		return Arrays.copyOf(array, size);
	}

	public static int indexOf(Object[] array, Class<?> type, int sequence) {
		if (isEmpty(array) || type == null) return -1;
		final int length = array.length;
		if (Integer.compareUnsigned(sequence - 1, length) >= 0) return -1;
		for (int i = 0; i < length; i++) {
			Object c = array[i];
			if (c != null && c.getClass() == type) {
				if (--sequence == 0) return i;
			}
		}
		return -1;
	}

	public static int indexOfFirst(Object[] array, Class<?> type) {
		if (isEmpty(array) || type == null) return -1;
		final int length = array.length;
		for (int i = 0; i < length; i++) {
			Object c = array[i];
			if (c != null && c.getClass() == type) return i;
		}
		return -1;
	}

	public static int indexOfLast(Object[] array, Class<?> type) {
		if (isEmpty(array) || type == null) return -1;
		for (int i = array.length - 1; i >= 0; i--) {
			Object c = array[i];
			if (c != null && c.getClass() == type) return i;
		}
		return -1;
	}

	public static <T> boolean isEmpty(T[] array) {
		return array == null || array.length == 0;
	}

}
