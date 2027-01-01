package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;

/** OriginOS ComponentResolver: restrict the OEM priority exception to the dialer. */
final class InstallerPatch {
    private static final String OWNER="Lcom/android/server/pm/resolution/ComponentResolver;";
    private static final String ARRAY="[Ljava/lang/String;";

    // Both initial registration and later rescans must use this exact field to decide
    // whether to skip IntentFilter.setPriority. No changes to the resolver's hot path.
    private static boolean consumer(WindowDex d,int cls,int field,String name,boolean direct) {
        if (!d.method(cls,name,direct)) return false;
        for (int p=0;p+12<=d.units;p++) {
            if (d.op(p)!=0x62 || d.word(p+1)!=field || d.word(p+2)!=0x1071 || d.word(p+4)!=d.word(p)>>8
                    || d.op(p+5)!=0x0c || d.word(p+6)!=0x2072 || (d.word(p+8)&15)!=d.word(p+5)>>8
                    || d.op(p+9)!=0x0a || d.word(p+10)!=(d.word(p+9)&0xff00 | 0x38)) continue;
            int target=p+10+d.word(p+11);
            if (target+3<=d.units && d.word(target)==0x206e
                    && d.call(d.word(p+3),"Ljava/util/Arrays;","asList")
                    && d.call(d.word(p+7),"Ljava/util/List;","contains")
                    && d.call(d.word(target+1),"Landroid/content/IntentFilter;","setPriority")) return true;
        }
        return false;
    }
    private static boolean pattern(WindowDex d,int cls,boolean patched) {
        if (!d.method(cls,"<clinit>",true) || d.units<10 || d.word(0)!=0x001a || d.word(2)!=0x011a
                || !d.named(d.word(1),"com.android.packageinstaller") || !d.named(d.word(3),"com.android.dialer")
                || d.word(4)!=(patched?0x1024:0x2024) || !d.type(d.word(5),ARRAY)
                || d.word(6)!=(patched?1:0x10) || d.word(7)!=0x000c || d.word(8)!=0x0069
                || !d.field(d.word(9),OWNER,"PRIORITY_PKG_LIST",ARRAY)) return false;
        int field=d.word(9);
        for (int p=10;p+7<=d.units;p++) {
            if (d.op(p)==0x62 && d.op(p+2)==0x1a && d.word(p+4)==0x2072
                    && d.field(d.word(p+1),OWNER,"PROTECTED_ACTIONS","Ljava/util/Set;")
                    && d.named(d.word(p+3),"android.intent.action.VIEW") && d.call(d.word(p+5),"Ljava/util/Set;","add"))
                return consumer(d,cls,field,"adjustPriority",true)
                        && consumer(d,cls,field,"fixProtectedFilterPriorities",false);
        }
        return false;
    }
    // The array is the first initializer. Keep its instruction size, string table and
    // all registers intact. The dormant string also identifies our reversible output.
    private static boolean change(byte[] jar,boolean restore) throws IOException {
        WindowDex found=null;
        for (int n=1;;n++) {
            WindowDex d=WindowDex.open(jar,n);
            if (d==null) break;
            for (int i=0;i<d.definitions();i++) {
                if (!d.owner(i,OWNER)) continue;
                if (found!=null) throw new IOException("组件解析器不唯一");
                if (!pattern(d,i,restore)) return false;
                d.method(i,"<clinit>",true);
                found=d;
            }
        }
        if (found==null) return false;
        found.put(4,restore?0x2024:0x1024);
        found.put(6,restore?0x10:1);
        found.finish();
        return true;
    }
    static void apply(byte[] jar) throws IOException {
        if (!change(jar,false)) throw new IOException("未匹配 OriginOS 安装器优先级规则");
    }
    static boolean restore(byte[] jar) throws IOException { return change(jar,true); }
}
