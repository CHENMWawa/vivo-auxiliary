package io.github.chenmwawa.vivoauxiliary;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** A shortcut, not a power switch: opening the shade never starts a root command. */
public final class CpuTileService extends TileService {
    @Override public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.tile_cpu));
        tile.updateTile();
    }
    @Override public void onClick() {
        super.onClick();
        if (isLocked()) unlockAndRun(this::open);
        else open();
    }
    private void open() {
        Intent intent = new Intent(this, CpuActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE));
    }
}
