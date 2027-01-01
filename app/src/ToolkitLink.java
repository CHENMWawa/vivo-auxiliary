package io.github.chenmwawa.vivoauxiliary;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;

/** A VAP contains just a few hundred bytes. Transfer the same ZIP without a shared file. */
final class ToolkitLink {
    static final String MANAGER = "io.github.chenmwawa.vivoauxiliary", TOOL = MANAGER + ".toolkit";
    static final String TYPE = "pack_type", DATA = "vap";
    static final int WINDOW = 1, DRM = 2, REQUEST = 3;
    static final String SCREENSHOT = "禁用截屏限制", MEDIA = "禁用 DRM 限制";

    private static Intent action(String peer) {
        return new Intent(peer + ".VAP").setPackage(peer);
    }
    static boolean linked(Activity host, String peer) {
        return installed(host, peer) && action(peer).resolveActivity(host.getPackageManager()) != null;
    }
    static boolean installed(Activity host, String peer) {
        return host.getPackageManager().checkSignatures(host.getPackageName(), peer) == PackageManager.SIGNATURE_MATCH;
    }
    static boolean from(Activity host, String peer) {
        return peer.equals(host.getCallingPackage()) && installed(host, peer);
    }
    static void open(Activity host, int type) {
        host.startActivityForResult(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(TOOL, MANAGER + ".ToolkitActivity").putExtra(TYPE, type), REQUEST);
    }
    static void send(Activity host, int type, byte[] zip) {
        Intent data = action(MANAGER).putExtra(TYPE, type).putExtra(DATA, zip);
        if (from(host, MANAGER)) {
            host.setResult(Activity.RESULT_OK, data);
            host.finish();
        } else {
            host.startActivityForResult(data, REQUEST);
        }
    }
    private ToolkitLink() {}
}
