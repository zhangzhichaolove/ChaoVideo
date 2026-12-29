package com.app.chao.chaoapp.cast;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.app.chao.chaoapp.R;
import com.app.chao.chaoapp.cast.DlnaCastManager.Device;

import java.util.List;

/** Only devices verified by this search are selectable. Status text is never a list item. */
public final class CastDevicePicker implements DlnaCastManager.DiscoveryCallback {
    public interface Selection {
        void select(Device device);
    }

    private final AlertDialog dialog;
    private final TextView status;
    private final ArrayAdapter<Device> devices;
    private boolean finished;

    public static AlertDialog show(Context context, DlnaCastManager manager, Selection select, Runnable pair) {
        CastDevicePicker picker = new CastDevicePicker(context, manager.getRecentDevices(), select, pair);
        picker.dialog.setOnDismissListener(ignored -> manager.cancelDiscovery());
        return picker.show(() -> manager.discover(picker));
    }

    CastDevicePicker(Context context, List<Device> recent, Selection select, Runnable pair) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(R.string.cast_device_picker_title)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.cast_search_again, null);
        if (pair != null) builder.setNeutralButton(R.string.cast_pair, (d, which) -> pair.run());

        View content = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_cast_devices, null);
        dialog = builder.setView(content).create();
        status = content.findViewById(R.id.cast_search_status);
        ListView list = content.findViewById(R.id.cast_discovered_devices);
        devices = new ArrayAdapter<Device>(builder.getContext(), android.R.layout.simple_list_item_1) {
            @Override @NonNull
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                TextView row = (TextView) super.getView(position, convertView, parent);
                Device device = getItem(position);
                row.setText(recent.contains(device)
                        ? context.getString(R.string.cast_recent_device, device.getName()) : device.getName());
                return row;
            }
        };
        list.setEmptyView(status);
        list.setAdapter(devices);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (!dialog.isShowing() || position < 0 || position >= devices.getCount()) return;
            Device target = devices.getItem(position);
            dialog.dismiss();
            select.select(target);
        });
    }

    AlertDialog show(Runnable search) {
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> start(search));
        start(search);
        return dialog;
    }

    private void start(Runnable search) {
        finished = false;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        status.setText(R.string.cast_searching);
        devices.clear();
        search.run();
    }

    @Override public void onDeviceFound(Device device) {
        if (!finished && dialog.isShowing() && devices.getPosition(device) < 0) devices.add(device);
    }

    @Override public void onFinished() {
        if (finished || !dialog.isShowing()) return;
        finished = true;
        status.setText(R.string.cast_no_device);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
    }

    @Override public void onError(String error) {
        if (finished || !dialog.isShowing()) return;
        finished = true;
        devices.clear();
        status.setText(dialog.getContext().getString(R.string.cast_search_failed, error));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
    }
}
