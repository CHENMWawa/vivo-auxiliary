package io.github.chenmwawa.vivoauxiliary;

import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import java.io.IOException;

/** Like the CPU page, use the module's lock and last applied snapshot, never the tile's cached state. */
public final class CpuTileService extends TileService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean switching;
    static Runnable onChanged;

    @Override public void onStartListening() {
        super.onStartListening();
        if (!switching) request(false);
    }
    @Override public void onClick() {
        super.onClick();
        if (isLocked()) unlockAndRun(() -> request(true));
        else request(true);
    }
    private void request(boolean toggle) {
        if (switching) return;
        switching = toggle;
        Screen.IO.execute(() -> {
            try {
                var state = new CpuConfig(Module.call(toggle ? "cpu-toggle" : "cpu-status"));
                main.post(() -> render(state, toggle));
            } catch (IOException e) { main.post(() -> render(null, toggle)); }
        });
    }
    private void render(CpuConfig state, boolean toggle) {
        if (toggle) {
            switching = false;
            if (onChanged != null) onChanged.run();
        }
        Tile tile = getQsTile();
        if (tile == null) return;
        String detail = state == null ? "无法访问模块" : state.status();
        tile.setState(state == null ? Tile.STATE_UNAVAILABLE : state.active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.tile_cpu));
        tile.setSubtitle(detail);
        tile.setStateDescription(detail);
        tile.updateTile();
    }
}
