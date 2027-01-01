package io.github.chenmwawa.vivoauxiliary;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;

public final class ToolkitActivity extends Screen {
    private static final int EXPORT_WINDOW=ToolkitLink.WINDOW, EXPORT_DRM=ToolkitLink.DRM;
    private Button inspect, drmInspect, export, drmExport, send, drmSend;
    private TextView status, detail, drmStatus, drmDetail;
    private boolean linked;
    private WindowPlan plan;
    private DrmPlan drm;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel=content("Auxiliary Toolkit");
        section(panel,"系统增强");
        LinearLayout source=card(panel);
        source.addView(text(ToolkitLink.SCREENSHOT,21,ink,true));
        TextView path=text(WindowPlan.SYSTEM.getPath(),14,muted,false);
        path.setPadding(0,dp(5),0,dp(10)); source.addView(path);
        inspect=wide(source,"反编译并分析",this::inspect); style(inspect,accent,onAccent);
        status=text("",16,ink,true); source.addView(status);
        detail=text("",13,muted,false); detail.setTypeface(Typeface.MONOSPACE); detail.setTextIsSelectable(true);
        detail.setPadding(0,dp(8),0,0); source.addView(detail);
        send=handoff(source,EXPORT_WINDOW);
        export=wide(source,"导出 Auxiliary 数据包",() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE,"Window-"+plan.source().substring(0,8)+".vap.zip"),EXPORT_WINDOW));
        status.setPadding(0,dp(16),0,0);
        LinearLayout drmCard=card(panel);
        drmCard.addView(text(ToolkitLink.MEDIA,21,ink,true));
        TextView drmPath=text("liboemcrypto.so",14,muted,false);
        drmPath.setPadding(0,dp(5),0,dp(10)); drmCard.addView(drmPath);
        drmInspect=wide(drmCard,"扫描并分析",this::inspectDrm); style(drmInspect,accent,onAccent);
        drmStatus=text("",16,ink,true); drmCard.addView(drmStatus);
        drmDetail=text("",13,muted,false); drmDetail.setTypeface(Typeface.MONOSPACE); drmDetail.setTextIsSelectable(true);
        drmDetail.setPadding(0,dp(8),0,0); drmCard.addView(drmDetail);
        drmSend=handoff(drmCard,EXPORT_DRM);
        drmExport=wide(drmCard,"导出 Auxiliary 数据包",() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE,"Drm-"+drm.id()+".vap.zip"),EXPORT_DRM));
        drmStatus.setPadding(0,dp(16),0,0);
        if (getIntent().getIntExtra(ToolkitLink.TYPE,0)==EXPORT_DRM) {
            panel.removeView(drmCard);
            panel.addView(drmCard,1);
        }
        display(null,"",""); displayDrm(null,"","");
        if (state!=null) {
            if (state.containsKey("plan")) {
                try { display(WindowPlan.read(new ByteArrayInputStream(state.getByteArray("plan"))),"已匹配",state.getString("source")); }
                catch (IOException ignored) {}
            }
            if (state.containsKey("drm")) {
                try { displayDrm(DrmPlan.read(new ByteArrayInputStream(state.getByteArray("drm"))),"已匹配",state.getString("drmDetail")); }
                catch (IOException ignored) {}
            }
        }
        TextView credit=text("Toolkit "+appVersion()+"  ·  截屏与 DRM 致谢 BlassGO",13,muted,false); panel.addView(credit);
    }
    private Button handoff(LinearLayout panel,int type) {
        Button button=wide(panel,"发送到 vivo Auxiliary",() -> {
            try {
                var zip=new ByteArrayOutputStream();
                if (type==EXPORT_WINDOW) plan.write(zip); else drm.write(zip);
                ToolkitLink.send(this,type,zip.toByteArray());
            } catch (IOException e) { toast("无法生成数据包"); }
        });
        style(button,accent,onAccent);
        return button;
    }
    @Override protected void onResume() {
        super.onResume();
        linked=ToolkitLink.linked(this,ToolkitLink.MANAGER);
        showLinks();
    }
    private void showLinks() {
        send.setVisibility(linked && plan!=null ? View.VISIBLE : View.GONE);
        drmSend.setVisibility(linked && drm!=null ? View.VISIBLE : View.GONE);
    }
    private void display(WindowPlan value,String message,String body) {
        plan=value; inspect.setEnabled(true);
        status.setText(message); status.setVisibility(message.isEmpty()? View.GONE:View.VISIBLE);
        detail.setText(body); detail.setVisibility(body.isEmpty()? View.GONE:View.VISIBLE);
        export.setVisibility(plan==null? View.GONE:View.VISIBLE);
        showLinks();
    }
    private void displayDrm(DrmPlan value,String message,String body) {
        drm=value; drmInspect.setEnabled(true);
        drmStatus.setText(message); drmStatus.setVisibility(message.isEmpty()? View.GONE:View.VISIBLE);
        drmDetail.setText(body); drmDetail.setVisibility(body.isEmpty()? View.GONE:View.VISIBLE);
        drmExport.setVisibility(drm==null? View.GONE:View.VISIBLE);
        showLinks();
    }
    private void inspect() {
        display(null,"分析中…",""); inspect.setEnabled(false);
        async(() -> {
            try { return WindowDecompiler.inspect(Files.readAllBytes(WindowPlan.SYSTEM.toPath())); }
            catch (IOException error) { return new WindowDecompiler.Analysis(null,error.getMessage()==null ? "无法读取系统框架" : error.getMessage()); }
        }, result -> {
            if (result.plan()==null) display(null,"无法生成数据包",result.source());
            else display(result.plan(),"已匹配",result.source()+"\n\nSHA-256  "+result.plan().source().substring(0,16)+"…");
        }, () -> display(null,"无法读取系统框架",""));
    }
    private void inspectDrm() {
        displayDrm(null,"分析中…",""); drmInspect.setEnabled(false);
        async(() -> {
            try { return DrmScanner.inspect(); }
            catch (IOException error) { return new DrmScanner.Analysis(null,error.getMessage()==null ? "无法读取 DRM 库" : error.getMessage()); }
        }, result -> {
            if (result.plan()==null) displayDrm(null,"无法生成数据包",result.source());
            else displayDrm(result.plan(),"已匹配",result.source()+"\n\nSHA-256  "+result.plan().first().substring(0,16)+"…");
        }, () -> displayDrm(null,"无法读取 DRM 库",""));
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (plan!=null) try {
            var out=new ByteArrayOutputStream(); plan.write(out);
            state.putByteArray("plan",out.toByteArray()); state.putString("source",detail.getText().toString());
        } catch (IOException ignored) {}
        if (drm!=null) try {
            var out=new ByteArrayOutputStream(); drm.write(out);
            state.putByteArray("drm",out.toByteArray()); state.putString("drmDetail",drmDetail.getText().toString());
        } catch (IOException ignored) {}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK) return;
        if (request==EXPORT_WINDOW && plan!=null) {
            WindowPlan selected=plan;
            async(() -> {
                try (var out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                    if (out==null) throw new IOException();
                    selected.write(out);
                }
                return true;
            }, ok -> toast("已导出"),() -> toast("导出失败"));
        } else if (request==EXPORT_DRM && drm!=null) {
            DrmPlan selected=drm;
            async(() -> {
                try (var out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                    if (out==null) throw new IOException();
                    selected.write(out);
                }
                return true;
            }, ok -> toast("已导出"),() -> toast("导出失败"));
        }
    }
}
