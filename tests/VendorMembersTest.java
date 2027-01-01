package io.github.chenmwawa.vivoauxiliary;

public final class VendorMembersTest {
    private static class Base {
        private boolean is_codec_pending;
        private void getIntoCodecChange(String device) { is_codec_pending = true; }
    }
    private static final class Codec extends Base {
        void getIntoCodecChange(int unrelated) { throw new AssertionError(); }
        void getOutCodecChange(String device) {}
    }
    private static final class Manager {
        private final Object mSbcLL = new Codec();
        private static Manager getInstance() { return new Manager(); }
    }
    public static void main(String[] args) throws Exception {
        var manager = VendorMembers.method(Manager.class, "getInstance").invoke(null);
        Object impl = VendorMembers.field(Manager.class, "mSbcLL").get(manager);
        Class<?> type = impl.getClass();
        VendorMembers.method(type, "getIntoCodecChange", String.class).invoke(impl, "A");
        if (!VendorMembers.field(type, "is_codec_pending").getBoolean(impl)) throw new AssertionError();
        VendorMembers.method(type, "getOutCodecChange", String.class).invoke(impl, "A");
        try {
            VendorMembers.method(type, "getOutCodecChange", Object.class);
            throw new AssertionError("wrong signature accepted");
        } catch (NoSuchMethodException expected) {}
        System.out.println("PASS private, inherited, runtime implementation and exact firmware signatures");
    }
}
