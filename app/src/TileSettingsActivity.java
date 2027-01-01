package io.github.chenmwawa.vivoauxiliary;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;

/** SystemUI resolves one preferences activity per package for both tiles. */
public final class TileSettingsActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ComponentName tile = getIntent().getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName.class);
        Class<?> page = new ComponentName(this, DirectTileService.class).equals(tile)
                ? BluetoothActivity.class : CpuActivity.class;
        startActivity(new Intent(this, page).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
