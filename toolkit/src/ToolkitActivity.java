package io.github.chenmwawa.vivoauxiliary;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;

public final class ToolkitActivity extends Screen {
    private Button inspect, export;
    private TextView status, detail;
    private WindowPlan plan;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel=content("Auxiliary Toolkit");
        section(panel,"系统框架");
        LinearLayout source=card(panel);
        source.addView(text("窗口截图限制",21,ink,true));
        TextView path=text(WindowPlan.SYSTEM.getPath(),14,muted,false);
        path.setPadding(0,dp(5),0,dp(10)); source.addView(path);
        inspect=wide(source,"反编译并分析",this::inspect); style(inspect,accent,onAccent);
        status=text("",16,ink,true); source.addView(status);
        detail=text("",13,muted,false); detail.setTypeface(Typeface.MONOSPACE); detail.setTextIsSelectable(true);
        detail.setPadding(0,dp(8),0,0); source.addView(detail);
        export=wide(source,"导出 Auxiliary 数据包",() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE,"Window-"+plan.source().substring(0,8)+".vap.zip"),1));
        status.setPadding(0,dp(16),0,0); display(null,"","");
        if (state!=null && state.containsKey("plan")) {
            try { display(WindowPlan.read(new ByteArrayInputStream(state.getByteArray("plan"))),"已匹配",state.getString("source")); }
            catch (IOException ignored) {}
        }
        TextView credit=text("Toolkit "+appVersion()+"  ·  致谢 BlassGO",13,muted,false); panel.addView(credit);
    }
    private void display(WindowPlan value,String message,String body) {
        plan=value; inspect.setEnabled(true);
        status.setText(message); status.setVisibility(message.isEmpty()? View.GONE:View.VISIBLE);
        detail.setText(body); detail.setVisibility(body.isEmpty()? View.GONE:View.VISIBLE);
        export.setVisibility(plan==null? View.GONE:View.VISIBLE);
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
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (plan==null) return;
        try {
            var out=new ByteArrayOutputStream(); plan.write(out);
            state.putByteArray("plan",out.toByteArray()); state.putString("source",detail.getText().toString());
        } catch (IOException ignored) {}
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result!=RESULT_OK || plan==null) return;
        WindowPlan selected=plan;
        async(() -> {
            try (var out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                if (out==null) throw new IOException();
                selected.write(out);
            }
            return true;
        }, ok -> toast("已导出"),() -> toast("导出失败"));
    }
}
