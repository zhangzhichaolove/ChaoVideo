package com.app.chao.chaoapp.cast;

import static org.junit.Assert.*;

import android.app.Activity;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.app.chao.chaoapp.R;
import com.app.chao.chaoapp.cast.DlnaCastManager.Device;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class CastDevicePickerTest {
    private ActivityController<Activity> controller;
    private CastDevicePicker picker;
    private AlertDialog dialog;
    private ListView list;
    private TextView status;
    private Device selected;
    private int searches;

    @Before public void openWithRememberedDevice() {
        controller = Robolectric.buildActivity(Activity.class).setup();
        Activity activity = controller.get();
        activity.setTheme(R.style.AppTheme);
        Device cached = new Device("电视", "location", "oldControl", "service", null, null);
        picker = new CastDevicePicker(activity, Collections.singletonList(cached),
                device -> selected = device, () -> {});
        dialog = picker.show(() -> searches++);
        list = dialog.findViewById(R.id.cast_discovered_devices);
        status = dialog.findViewById(R.id.cast_search_status);
    }

    @After public void close() {
        if (dialog != null) dialog.dismiss();
        controller.close();
    }

    private void assertStatusOnly() {
        assertEquals(0, list.getCount());
        assertEquals(View.GONE, list.getVisibility());
        assertEquals(View.VISIBLE, status.getVisibility());
        assertFalse(status.isClickable());
        assertFalse(status.performClick());
        // Even a queued click at an obsolete position cannot select a cached address.
        list.performItemClick(null, 0, 0);
        assertNull(selected);
        assertTrue(dialog.isShowing());
    }

    @Test public void failureCannotCastToRememberedDeviceOrBecomeAnEmptyResult() {
        assertStatusOnly();
        picker.onError("EPERM");
        picker.onFinished();
        assertTrue(status.getText().toString().contains("EPERM"));
        assertStatusOnly();
        assertEquals(View.VISIBLE, dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getVisibility());
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        assertEquals(2, searches);
        assertEquals(controller.get().getString(R.string.cast_searching), status.getText().toString());
        picker.onFinished();
        assertEquals(controller.get().getString(R.string.cast_no_device), status.getText().toString());
        assertStatusOnly();
    }

    @Test public void onlyTheNewlyDiscoveredInstanceCanBeSelected() {
        Device live = new Device("客厅", "location", "newControl", "service", null, null);
        picker.onDeviceFound(live);
        picker.onDeviceFound(live);
        picker.onFinished();
        assertEquals(1, list.getCount());
        assertEquals(View.GONE, status.getVisibility());
        TextView row = (TextView) list.getAdapter().getView(0, null, list);
        assertEquals(controller.get().getString(R.string.cast_recent_device, "客厅"), row.getText().toString());
        list.performItemClick(row, 0, 0);
        assertSame(live, selected);
        assertFalse(dialog.isShowing());
    }

    @Test public void retryRemovesOldRowsAndDismissalIgnoresLateCallbacks() {
        Device device = new Device("电视", "location", "control", "service", null, null);
        picker.onDeviceFound(device);
        picker.onFinished();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertStatusOnly();
        dialog.dismiss();
        picker.onDeviceFound(device);
        assertEquals(0, list.getCount());
    }
}
