package top.niunaijun.blackbox.utils;

import android.os.Bundle;
import android.os.Parcel;

/**
 * Encodes Intent extras while they are outside a guest class loader.
 */
public final class IntentExtrasCodec {
    private IntentExtrasCodec() {
    }

    public static byte[] encode(Bundle extras) {
        if (extras == null) {
            return null;
        }
        Parcel parcel = Parcel.obtain();
        try {
            extras.writeToParcel(parcel, 0);
            return parcel.marshall();
        } finally {
            parcel.recycle();
        }
    }

    public static Bundle decode(byte[] data, ClassLoader classLoader) {
        if (data == null) {
            return null;
        }
        Parcel parcel = Parcel.obtain();
        try {
            parcel.unmarshall(data, 0, data.length);
            parcel.setDataPosition(0);
            Bundle extras = Bundle.CREATOR.createFromParcel(parcel);
            extras.setClassLoader(classLoader);
            return extras;
        } finally {
            parcel.recycle();
        }
    }
}
