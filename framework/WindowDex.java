package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.Adler32;
import java.util.zip.CRC32;

/** Narrow verifier and in-place writer for a stored, standard DEX in the local system JAR. */
final class WindowDex {
    private static final String WINDOW = "Lcom/android/server/wm/WindowState;";
    private static final String LAYOUT = "Landroid/view/WindowManager$LayoutParams;";
    private final byte[] jar;
    private final ByteBuffer dex;
    private final int local, central;
    private int cursor, code, self;
    int units;

    static WindowDex open(byte[] jar,int number) throws IOException {
        if (number < 1) return null;
        String name = number == 1 ? "classes.dex" : "classes"+number+".dex";
        ByteBuffer b = ByteBuffer.wrap(jar).order(ByteOrder.LITTLE_ENDIAN);
        int end = jar.length-22;
        while (end >= Math.max(0,jar.length-65557) && (b.getInt(end)!=0x06054b50 || end+22+b.getChar(end+20)!=jar.length)) end--;
        if (end < Math.max(0,jar.length-65557)) throw new IOException("ZIP 目录不可用");
        int p = b.getInt(end+16);
        for (int i=0; i<b.getChar(end+10); i++) {
            if (b.getInt(p)!=0x02014b50) throw new IOException("ZIP 目录不匹配");
            int len = b.getChar(p+28);
            if (name.equals(new String(jar,p+46,len,StandardCharsets.UTF_8))) {
                int h = b.getInt(p+42);
                if (b.getChar(p+10)!=0 || (b.getChar(h+6)&9)!=0 || b.getInt(h)!=0x04034b50)
                    throw new IOException("需要未压缩的标准 DEX");
                int start = h+30+b.getChar(h+26)+b.getChar(h+28);
                return new WindowDex(jar,h,p,ByteBuffer.wrap(jar,start,b.getInt(p+24)).slice().order(ByteOrder.LITTLE_ENDIAN));
            }
            p += 46+len+b.getChar(p+30)+b.getChar(p+32);
        }
        return null;
    }
    private WindowDex(byte[] jar,int local,int central,ByteBuffer dex) throws IOException {
        this.jar=jar; this.local=local; this.central=central; this.dex=dex;
        String magic = new String(jar,dex.arrayOffset(),7,StandardCharsets.US_ASCII);
        if (!magic.matches("dex\n0(3[5-9]|40)") || at(32)!=dex.capacity() || at(36)!=112)
            throw new IOException("暂不支持此 DEX 格式");
    }
    private int at(int p) { return dex.getInt(p); }
    private int half(int p) { return dex.getChar(p); }
    private int uleb() {
        int value=0, shift=0, b;
        do { b=dex.get(cursor++)&255; value|=(b&127)<<shift; shift+=7; } while (b>=128);
        return value;
    }
    // All identifiers used by this recipe are ASCII.
    boolean named(int string,String name) {
        int p=at(at(60)+4*string);
        if (dex.get(p)!=name.length()) return false;
        for (int i=0;i<name.length();i++) if (dex.get(p+1+i)!=name.charAt(i)) return false;
        return true;
    }
    boolean type(int index,String name) { return named(at(at(68)+4*index),name); }
    boolean field(int index,String owner,String name,String kind) {
        int p=at(84)+8*index;
        return type(half(p),owner) && named(at(p+4),name) && type(half(p+2),kind);
    }
    int definitions() { return at(96); }
    // Locate a method on its defining class, never by a raw byte pattern in the archive.
    boolean owner(int definition,String descriptor) {
        return type(at(at(100)+32*definition),descriptor);
    }
    boolean method(int definition) {
        return definition>=0 && definition<definitions() && owner(definition,WINDOW)
                && method(definition,"isSecureLocked",false) && half(code-14)==1;
    }
    boolean method(int definition,String name,boolean directMethod) {
        int cls=at(100)+32*definition;
        cursor=at(cls+24);
        int fields=uleb()+uleb(), direct=uleb(), virtual=uleb();
        for (int i=0;i<fields;i++) { uleb(); uleb(); }
        if (!directMethod) for (int i=0;i<direct;i++) { uleb(); uleb(); uleb(); }
        int id=0;
        for (int i=0;i<(directMethod?direct:virtual);i++) {
            id+=uleb(); uleb(); int item=uleb(), m=at(92)+8*id;
            if (!named(at(m+4),name) || item==0 || half(m)!=at(cls)) continue;
            int proto=at(76)+12*half(m+2);
            if (name.equals("isSecureLocked") && (!type(at(proto+4),"Z") || at(proto+8)!=0)) continue;
            if (name.equals("<clinit>") && (!type(at(proto+4),"V") || at(proto+8)!=0 || half(item+2)!=0)) continue;
            self=half(item)-1; code=item+16; units=at(item+12);
            return true;
        }
        return false;
    }
    boolean call(int index,String owner,String name) {
        int m=at(92)+8*index;
        return type(half(m),owner) && named(at(m+4),name);
    }
    void put(int pc,int value) { dex.putChar(code+2*pc,(char)value); }
    int word(int pc) { return half(code+2*pc); }
    int op(int pc) { return word(pc)&255; }
    int a(int pc) { return (word(pc)>>8)&15; }
    int b(int pc) { return word(pc)>>12; }
    int branch(int pc) { return pc+6+(op(pc+6)==0x12 ? 1 : 0); }
    boolean matches(int pc) { return matches(pc,0x2000); }
    boolean matches(int pc,int mask) {
        if (pc<0 || pc>units-9 || op(pc)!=0x54 || b(pc)!=self || !field(word(pc+1),WINDOW,"mAttrs",LAYOUT)) return false;
        if (op(pc+2)!=0x52 || b(pc+2)!=a(pc) || !field(word(pc+3),LAYOUT,"flags","I")) return false;
        if (op(pc+4)!=0xd5 || b(pc+4)!=a(pc+2) || word(pc+5)!=mask) return false;
        int test=branch(pc);
        return (test==pc+6 || a(pc+6)!=a(pc+4)) && op(test)==0x38 && word(test)>>8==a(pc+4)
                && word(test+1)>2 && test+word(test+1)<units;
    }
    // Only the window flag mask changes; the following sensitive-content and policy checks stay intact.
    void transform(int pc) {
        put(pc+5,0);
        finish();
    }
    void finish() {
        int offset=dex.arrayOffset(), len=dex.capacity();
        var sha=WindowPlan.digest("SHA-1"); sha.update(jar,offset+32,len-32);
        System.arraycopy(sha.digest(),0,jar,offset+12,20);
        var adler=new Adler32(); adler.update(jar,offset+12,len-12); dex.putInt(8,(int)adler.getValue());
        var crc=new CRC32(); crc.update(jar,offset,len);
        ByteBuffer archive=ByteBuffer.wrap(jar).order(ByteOrder.LITTLE_ENDIAN);
        archive.putInt(local+14,(int)crc.getValue()); archive.putInt(central+16,(int)crc.getValue());
    }
}
