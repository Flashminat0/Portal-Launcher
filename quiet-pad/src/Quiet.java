package com.kyozx.padquiet;
/** Takes the controller's USB signal, which comes at every wake, so no Remote Play app opens by itself. It is allowed over the lock screen:
 *  without that Android's own lock screen showed for a moment between the launcher's welcome screen and itself. */
public class Quiet extends android.app.Activity {
  @Override protected void onCreate(android.os.Bundle b) { super.onCreate(b); finish(); }
}
