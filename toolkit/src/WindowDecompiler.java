package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;
import java.util.Locale;

/** Decode the WindowState predicate, folding the field loads, mask and conditional into one expression. */
final class WindowDecompiler {
    record Analysis(WindowPlan plan,String source) {}

    static Analysis inspect(byte[] jar) throws IOException {
        InstallerPatch.restore(jar); // VAPs always refer to the unmodified installer policy.
        String input=WindowPlan.sha(jar);
        for (int n=1;;n++) {
            WindowDex dex=WindowDex.open(jar,n);
            if (dex==null) throw new IOException("未找到窗口策略方法");
            for (int d=0;d<dex.definitions();d++) {
                if (!dex.method(d)) continue;
                int site=-1;
                for (int pc=0;pc<dex.units;pc+=width(dex,pc)) {
                    if (!dex.matches(pc)) continue;
                    if (site>=0) throw new IOException("窗口判断不唯一");
                    site=pc;
                }
                if (site<0) throw new IOException("未匹配原始窗口判断，请检查现有框架覆盖");
                int branch=dex.branch(site);
                String text=String.format(Locale.ROOT,"%s · WindowState.isSecureLocked()\n\n"
                        +"%04x  v%d = this.mAttrs\n%04x  v%d = v%d.flags\n%04x  v%d = v%d & 0x%04x\n%04x  if (v%d == 0) goto %04x\n\n"
                        +"if ((mAttrs.flags & FLAG_SECURE) != 0) { … }",
                        n==1 ? "classes.dex" : "classes"+n+".dex",site,dex.a(site),site+2,dex.a(site+2),dex.b(site+2),
                        site+4,dex.a(site+4),dex.b(site+4),dex.word(site+5),branch,dex.word(branch)>>8,branch+dex.word(branch+1));
                dex.transform(site);
                return new Analysis(new WindowPlan(input,WindowPlan.sha(jar),n,d,site),text);
            }
        }
    }
    // DEX instruction sizes in 16-bit code units. Payloads are data, not instructions.
    private static int width(WindowDex dex,int pc) throws IOException {
        int op=dex.op(pc);
        if (op==0 && dex.word(pc)!=0) throw new IOException("暂不支持此分支表");
        if (op==0x18) return 5;
        if (op==0xfa || op==0xfb) return 4;
        if (op==0x03 || op==0x06 || op==0x09 || op==0x14 || op==0x17 || op==0x1b || op==0x24 || op==0x25
                || op==0x26 || op>=0x2a && op<=0x2c || op>=0x6e && op<=0x78 || op==0xfc || op==0xfd) return 3;
        if (op==0x02 || op==0x05 || op==0x08 || op==0x13 || op==0x15 || op==0x16 || op==0x19 || op==0x1a
                || op==0x1c || op==0x1f || op==0x20 || op==0x22 || op==0x23 || op==0x29 || op>=0x2d && op<=0x3d
                || op>=0x44 && op<=0x6d || op>=0x90 && op<=0xaf || op>=0xd0 && op<=0xe2 || op>=0xfe) return 2;
        return 1;
    }
}
