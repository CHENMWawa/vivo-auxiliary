// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Passive tiles: query afresh each time the shade starts listening. */
public final class DirectTileService extends TileService {
    private BackendCoordinator backend;
    private final Runnable observer = this::render;

    @Override public void onCreate() {
        super.onCreate();
        backend = BackendCoordinator.get(this);
    }
    @Override public void onStartListening() {
        super.onStartListening();
        backend.observe(observer);
        backend.refresh();
        render();
    }
    @Override public void onStopListening() {
        backend.remove(observer);
        super.onStopListening();
    }
    @Override public void onDestroy() {
        backend.remove(observer);
        super.onDestroy();
    }
    @Override public void onClick() {
        super.onClick();
        if (isLocked()) unlockAndRun(backend::toggle);
        else backend.toggle();
    }
    private void render() {
        Tile tile = getQsTile();
        if (tile == null) return;
        BackendState.Snapshot snapshot = backend.state();
        tile.setState(snapshot.state == BackendState.DISABLED ? Tile.STATE_UNAVAILABLE
                : snapshot.active() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.tile_direct));
        tile.setSubtitle(snapshot.state.title);
        tile.setStateDescription(snapshot.state.title);
        tile.updateTile();
    }
}
