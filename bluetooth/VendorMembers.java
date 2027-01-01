package io.github.chenmwawa.vivoauxiliary;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** OriginOS builds differ in the visibility and declaring class of the same members. */
final class VendorMembers {
    static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        return find(type, c -> c.getDeclaredField(name));
    }
    static Method method(Class<?> type, String name, Class<?>... params) throws ReflectiveOperationException {
        return find(type, c -> c.getDeclaredMethod(name, params));
    }
    private interface Lookup<T> { T get(Class<?> type) throws ReflectiveOperationException; }
    private static <T extends AccessibleObject> T find(Class<?> type, Lookup<T> lookup) throws ReflectiveOperationException {
        while (true) {
            try {
                T member = lookup.get(type);
                member.setAccessible(true);
                return member;
            } catch (NoSuchFieldException | NoSuchMethodException missing) {
                type = type.getSuperclass();
                if (type == null || type == Object.class) throw missing;
            }
        }
    }
    private VendorMembers() {}
}
