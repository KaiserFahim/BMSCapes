/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.bms.capes.CapeLogic;

public final class BackLogic {
    private BackLogic() {
    }

    public static List<Integer> appendPassenger(List<Integer> list, int n) {
        if (list.contains(n)) {
            return List.copyOf(list);
        }
        ArrayList<Integer> arrayList = new ArrayList<Integer>(list);
        arrayList.add(n);
        return List.copyOf(arrayList);
    }

    public static Kind choose(boolean bl, boolean bl2, Preferences preferences) {
        if (bl2 && preferences.cosmetic) {
            return Kind.COSMETIC;
        }
        if (bl && preferences.armor) {
            return Kind.ARMOR;
        }
        return Kind.NONE;
    }

    public static byte skinParts(int n, NativeMode nativeMode, boolean bl) {
        int n2 = n & 0xFF;
        if (bl || nativeMode == NativeMode.OFF) {
            n2 &= 0xFFFFFFFE;
        } else if (nativeMode == NativeMode.ON) {
            n2 |= 1;
        }
        return (byte)n2;
    }

    public static CapeLogic.Motion attached(boolean bl, float f, float f2, float f3) {
        return new CapeLogic.Motion(bl ? 28.64789f : 0.0f, 0.0f, bl ? f2 : f, f3 + (bl ? 0.04f : 0.0f));
    }

    public record Preferences(boolean armor, boolean cosmetic, NativeMode minecraft) {
    }

    public static enum Kind {
        NONE,
        ARMOR,
        COSMETIC;

    }

    public static enum NativeMode {
        AUTO,
        ON,
        OFF;


        public NativeMode next() {
            return NativeMode.values()[(this.ordinal() + 1) % NativeMode.values().length];
        }

        public static NativeMode parse(String string) {
            try {
                return NativeMode.valueOf(string.toUpperCase(Locale.ROOT));
            }
            catch (RuntimeException runtimeException) {
                return AUTO;
            }
        }
    }
}

