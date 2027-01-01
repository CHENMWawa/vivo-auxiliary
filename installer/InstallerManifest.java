package io.github.chenmwawa.vivoauxiliary;

import android.content.res.XmlResourceParser;
import java.io.IOException;
import org.xmlpull.v1.XmlPullParser;

/** Check the declared filters, not live priorities (which may already be normalized). */
final class InstallerManifest {
    private static final String NS="http://schemas.android.com/apk/res/android";
    private static final String MIME="application/vnd.android.package-archive";

    static void check(String path) throws Exception {
        Class<?> assets=Class.forName("android.content.res.ApkAssets");
        Object apk=assets.getMethod("loadFromPath",String.class).invoke(null,path);
        try (var xml=(XmlResourceParser)assets.getMethod("openXml",String.class).invoke(apk,"AndroidManifest.xml")) {
            inspect(xml);
        } finally { assets.getMethod("close").invoke(apk); }
    }
    private static void inspect(XmlResourceParser xml) throws Exception {
        String activity=null, type=null;
        boolean positive=false, view=false, install=false, other=false, matched=false;
        for (int event=xml.next();event!=XmlPullParser.END_DOCUMENT;event=xml.next()) {
            if (event==XmlPullParser.START_TAG) {
                String name=xml.getAttributeValue(NS,"name");
                switch (xml.getName()) {
                    case "manifest" -> {
                        if (!"com.android.packageinstaller".equals(xml.getAttributeValue(null,"package")))
                            throw new IOException("Unexpected installer");
                    }
                    case "activity", "activity-alias" -> activity=name;
                    case "intent-filter" -> {
                        positive=activity!=null && xml.getAttributeIntValue(NS,"priority",0)>0;
                        view=install=other=false; type=null;
                    }
                    case "action" -> {
                        if ("android.intent.action.VIEW".equals(name)) view=true;
                        else if ("android.intent.action.INSTALL_PACKAGE".equals(name)) install=true;
                        else if (positive && ("android.intent.action.SEND".equals(name) || "android.intent.action.SENDTO".equals(name)
                                || "android.intent.action.SEND_MULTIPLE".equals(name))) throw new IOException("Unexpected sharing filter");
                        else other=true;
                    }
                    case "data" -> {
                        String mime=xml.getAttributeValue(NS,"mimeType");
                        if (mime!=null) type=type==null ? mime : "multiple";
                    }
                }
            } else if (event==XmlPullParser.END_TAG) {
                switch (xml.getName()) {
                    case "activity", "activity-alias" -> activity=null;
                    case "intent-filter" -> {
                        if (positive && view) {
                            if (other || !("com.android.packageinstaller.InstallStart".equals(activity) || ".InstallStart".equals(activity)))
                                throw new IOException("Unknown privileged VIEW activity");
                            if (MIME.equals(type) && install) matched=true;
                            else if (!"*/apk.1".equals(type) || install) throw new IOException("Unexpected installer filter");
                        }
                        positive=false;
                    }
                }
            }
        }
        if (!matched) throw new IOException("No shared APK filter");
    }
}
