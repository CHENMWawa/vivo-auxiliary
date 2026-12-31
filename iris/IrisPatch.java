import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.zip.Adler32;
import java.util.zip.CRC32;

/** Installer only. Match the service lookup in this device's DEX, never a firmware offset. */
public final class IrisPatch {
    private static final String OWNER = "Lcom/android/server/display/color/displayenhance/DisplayEnhanceIrisConfig;";
    private static final String AIDL = "Lvendor/pixelworks/hardware/display/IIris;";
    private static final String HIDL = "Lvendor/pixelworks/hardware/display/V1_0/IIris;";
    private static final String SB = "Ljava/lang/StringBuilder;", STR = "Ljava/lang/String;";
    private final ByteBuffer dex;
    private int code;
    private IrisPatch(ByteBuffer dex) { this.dex = dex; }
    private int at(int p) { return dex.getInt(p); }
    private int half(int p) { return dex.getChar(p); }
    private int uleb() {
        int value = 0, shift = 0, b;
        do { b = dex.get() & 255; value |= (b & 127) << shift; shift += 7; } while (b >= 128);
        return value;
    }
    private boolean named(int index, String name) {
        int p = at(at(60) + 4*index);
        if (dex.get(p) != name.length()) return false;
        for (int i=0; i<name.length(); i++) if (dex.get(p+1+i) != name.charAt(i)) return false;
        return true;
    }
    private boolean type(int id,String name) { return named(at(at(68)+4*id),name); }
    private boolean field(int id,String owner,String name,String kind) {
        int p = at(84)+8*id;
        return type(half(p),owner) && named(at(p+4),name) && type(half(p+2),kind);
    }
    private boolean method(int id,String owner,String name,String result,String arg) {
        int p = at(92)+8*id;
        if (!type(half(p),owner) || !named(at(p+4),name)) return false;
        int proto = at(76)+12*half(p+2), args = at(proto+8);
        return type(at(proto+4),result) && (arg==null ? args==0 : args!=0 && at(args)==1 && type(half(args+4),arg));
    }
    private boolean locate() {
        for (int n=0; n<at(96); n++) {
            int cls = at(100)+32*n;
            if (!type(at(cls),OWNER)) continue;
            dex.position(at(cls+24));
            int fields = uleb()+uleb(), direct = uleb(); uleb();
            for (int i=0;i<fields;i++) { uleb(); uleb(); }
            int id = 0;
            for (int i=0;i<direct;i++) {
                id+=uleb(); int flags=uleb(), item=uleb();
                if ((flags&8)==0 || item==0 || !method(id,OWNER,"getService","I",null)) continue;
                code = item+16;
                return half(item)>=3 && half(item+2)==0 && at(item+12)>=53;
            }
        }
        return false;
    }
    private int w(int pc) { return half(code+2*pc); }
    private boolean match(int pc,int... words) {
        for (int v:words) if (w(pc++)!=v) return false;
        return true;
    }
    private void write(int... words) {
        for (int i=0;i<words.length;i++) dex.putChar(code+2*(5+i),(char)words[i]);
    }
    private boolean toggle() throws IOException {
        int aidl=w(2), hidl=w(43), end=3+w(4);
        if (end<52 || end>=at(code-4) || w(end)!=0x000f || !match(0,0x0012,0x0162,aidl,0x0139)
                || !field(aidl,OWNER,"mAidlIrisService",AIDL) || !field(hidl,OWNER,"mHidlIrisService",HIDL)
                || !match(34,0x0169,aidl,0x0228,0x010d,0x0162,aidl,0x0139,end-40,0x0162,hidl,0x0139,end-44,0x0071)
                || !method(w(47),HIDL,"getService",HIDL,null) || !match(48,0,0x010c,0x0169,hidl))
            throw new IOException("Iris service branches differ");
        if (!match(28,1,0x010c,0x1071,w(31),1,0x010c)
                || !method(w(31),"Lvendor/pixelworks/hardware/display/IIris$Stub;","asInterface",AIDL,"Landroid/os/IBinder;"))
            throw new IOException("Iris AIDL interface differs");
        boolean cached=match(5,0x0162,hidl,0x0139,end-7,0x0122) && type(w(10),SB)
                && match(11,0x0262,w(12),0x2070,w(14),0x0021) && field(w(12),AIDL,"DESCRIPTOR",STR)
                && method(w(14),SB,"<init>","V",STR);
        if (!cached && (!match(5,0x0122,w(6),0x1070,w(8),1,0x0262,w(11),0x206e,w(19),0x0021,0x010c)
                || !type(w(6),SB) || !method(w(8),SB,"<init>","V",null) || !field(w(11),AIDL,"DESCRIPTOR",STR)))
            throw new IOException("Iris descriptor differs");
        if (!method(w(19),SB,"append",SB,STR) || w(16)!=0x021a || !named(w(17),"/default")
                || !match(18,0x206e,w(19),0x0021,0x010c,0x106e,w(23),1,0x010c,0x1071)
                || !method(w(23),SB,"toString",STR,null)
                || !method(w(27),"Landroid/os/ServiceManager;","waitForDeclaredService","Landroid/os/IBinder;",STR))
            throw new IOException("Iris AIDL lookup differs");
        // An upgrade may see the last module's mounted output. Recover its stock identity too.
        if (cached) {
            write(0x0122,w(10),0x1070,constructor(null),1,0x0262,w(12),0x206e,w(19),0x0021,0x010c);
            return true;
        }
        // StringBuilder(descriptor) frees four code units for the HIDL fast path.
        write(0x0162,hidl,0x0139,end-7,0x0122,w(6),0x0262,w(11),0x2070,constructor(STR),0x0021);
        return false;
    }
    private int constructor(String arg) throws IOException {
        for (int i=0;i<at(88);i++) if (method(i,SB,"<init>","V",arg)) return i;
        throw new IOException("StringBuilder constructor missing");
    }
    private static boolean toggle(byte[] jar) throws Exception {
        ByteBuffer zip=ByteBuffer.wrap(jar).order(ByteOrder.LITTLE_ENDIAN);
        int e=jar.length-22;
        while (e>=0 && (zip.getInt(e)!=0x06054b50 || e+22+zip.getChar(e+20)!=jar.length)) e--;
        if (e<0) throw new IOException("Missing ZIP directory");
        int p=zip.getInt(e+16);
        for (int n=0;n<zip.getChar(e+10);n++) {
            int entry=p, len=zip.getChar(p+28), local=zip.getInt(p+42);
            p+=46+len+zip.getChar(p+30)+zip.getChar(p+32);
            if (!new String(jar,entry+46,len,StandardCharsets.US_ASCII).matches("classes[0-9]*\\.dex")) continue;
            if (zip.getInt(entry)!=0x02014b50 || zip.getInt(local)!=0x04034b50 || zip.getChar(entry+10)!=0 || (zip.getChar(local+6)&9)!=0) continue;
            int start=local+30+zip.getChar(local+26)+zip.getChar(local+28), size=zip.getInt(entry+24);
            ByteBuffer dex=ByteBuffer.wrap(jar,start,size).slice().order(ByteOrder.LITTLE_ENDIAN);
            if (!new String(jar,start,7,StandardCharsets.US_ASCII).matches("dex\n0(3[5-9]|40)") || dex.getInt(32)!=size || dex.getInt(36)!=112) continue;
            IrisPatch target=new IrisPatch(dex);
            if (!target.locate()) continue;
            boolean cached=target.toggle();
            MessageDigest sha=MessageDigest.getInstance("SHA-1"); sha.update(jar,start+32,size-32);
            System.arraycopy(sha.digest(),0,jar,start+12,20);
            Adler32 adler=new Adler32(); adler.update(jar,start+12,size-12); dex.putInt(8,(int)adler.getValue());
            CRC32 crc=new CRC32(); crc.update(jar,start,size);
            zip.putInt(local+14,(int)crc.getValue()); zip.putInt(entry+16,(int)crc.getValue());
            return cached;
        }
        throw new IOException("No matching Iris method");
    }
    private static String hash(byte[] jar) throws Exception {
        StringBuilder out=new StringBuilder(64);
        for (byte b:MessageDigest.getInstance("SHA-256").digest(jar)) out.append(Integer.toHexString(256+(b&255)),1,3);
        return out.toString();
    }
    public static void main(String[] args) {
        try {
            Path source=Path.of(args[0]), output=Path.of(args[1]);
            byte[] jar=Files.readAllBytes(source);
            String input=hash(jar);
            boolean cached=toggle(jar);
            if (cached) Files.copy(source,output); else Files.write(output,jar);
            Files.write(Path.of(args[2]),(input+"\n"+hash(jar)+"\n").getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) { System.err.println("Iris: "+e.getMessage()); System.exit(1); }
    }
}
