package com.kyozx.portalhome;

import android.app.Activity;
import android.app.admin.*;
import android.content.*;

/** Turns the screen off from the home screen's power sign. Android wants the player's yes once; the only right asked for is locking the screen. */
public class Sleep extends DeviceAdminReceiver {
    static boolean allowed(Context c) { return c.getSystemService(DevicePolicyManager.class).isAdminActive(new ComponentName(c, Sleep.class)); }
    static boolean can(Context c) { return allowed(c) || Quick.opens(c, new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)); }
    static void now(Activity a) {
        if (allowed(a)) { a.getSystemService(DevicePolicyManager.class).lockNow(); return; }
        try { a.startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(a, Sleep.class))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, Home.say("Chỉ dùng để tắt màn hình từ màn hình chính.", "Only used to turn the screen off from the home screen."))); }
        catch (ActivityNotFoundException e) { Home.missing(a); }
    }
}
