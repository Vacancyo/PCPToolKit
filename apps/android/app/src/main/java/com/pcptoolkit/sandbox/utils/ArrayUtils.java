package com.pcptoolkit.sandbox.utils;

import java.util.Arrays;

public class ArrayUtils {

	public static <T> T[] trimToSize(T[] array, int size) {
		if (array == null || size <= 0) {
			return null;
		}
		if (array.length == size) {
			return array;
		}
		return Arrays.copyOf(array, size);
	}

	public static int indexOfFirst(Object[] array, Class<?> type) {
		return indexOf(array, type, 1);
	}

	public static int indexOf(Object[] array, Class<?> type, int sequence) {
		if (isEmpty(array) || sequence <= 0) {
			return -1;
		}
		int matchCount = 0;
		for (int i = 0; i < array.length; i++) {
			Object candidate = array[i];
			if (candidate != null && candidate.getClass() == type) {
				matchCount++;
				if (matchCount == sequence) {
					return i;
				}
			}
		}
		return -1;
	}

	public static int indexOfLast(Object[] array, Class<?> type) {
		if (isEmpty(array)) {
			return -1;
		}
		for (int i = array.length - 1; i >= 0; i--) {
			Object candidate = array[i];
			if (candidate != null && candidate.getClass() == type) {
				return i;
			}
		}
		return -1;
	}

	public static <T> boolean isEmpty(T[] array) {
		return array == null || array.length == 0;
	}


}
