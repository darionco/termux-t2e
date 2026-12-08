package com.termux.app;

import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;

@RequiresApi(api = Build.VERSION_CODES.N)
public final class TermuxAwakeTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile(TermuxService.isWakeLockHeld());
    }

    @Override
    public void onClick() {
        super.onClick();
        boolean turnOn = !TermuxService.isWakeLockHeld();
        Intent intent = new Intent(this, TermuxService.class);
        intent.setAction(turnOn ? TERMUX_SERVICE.ACTION_WAKE_LOCK : TERMUX_SERVICE.ACTION_WAKE_UNLOCK);
        if (turnOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        updateTile(turnOn);
    }

    private void updateTile(boolean active) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel("Termux Awake");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(active ? "Always on" : "Can sleep");
        }
        tile.updateTile();
    }
}
