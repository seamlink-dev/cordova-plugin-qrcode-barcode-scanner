/**
 * PhoneGap is available under *either* the terms of the modified BSD license *or* the
 * MIT License (2008). See http://opensource.org/licenses/alphabetical for full text.
 *
 * Copyright (c) Matt Kane 2010
 * Copyright (c) 2011, IBM Corporation
 * Copyright (c) 2013, Maciej Nux Jaros
 */
package com.phonegap.plugins.barcodescanner;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;

import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.PluginResult;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Opens {@link ScanActivity} (CameraX + ML Kit) and returns the scanned result.
 *
 * @sa https://github.com/apache/cordova-android/blob/master/framework/src/org/apache/cordova/CordovaPlugin.java
 */
public class BarcodeScanner extends CordovaPlugin {
    public static final int REQUEST_CODE = 0x0ba7c;
    private static final int PERMISSION_REQUEST_SCAN = 0;

    private static final String SCAN = "scan";
    private static final String CANCELLED = "cancelled";
    private static final String FORMAT = "format";
    private static final String TEXT = "text";

    // JS options
    private static final String PREFER_FRONTCAMERA = "preferFrontCamera";
    private static final String ORIENTATION = "orientation";
    private static final String SHOW_FLIP_CAMERA_BUTTON = "showFlipCameraButton";
    private static final String SHOW_TORCH_BUTTON = "showTorchButton";
    private static final String TORCH_ON = "torchOn";
    private static final String DISABLE_BEEP = "disableSuccessBeep";
    private static final String FORMATS = "formats";
    private static final String PROMPT = "prompt";

    private static final String LOG_TAG = "BarcodeScanner";

    private static final String[] PERMISSIONS = { Manifest.permission.CAMERA };

    private JSONArray requestArgs;
    private CallbackContext callbackContext;

    /**
     * Executes the request.
     *
     * @param action          The action to execute.
     * @param args            The exec() arguments.
     * @param callbackContext The callback context used when calling back into JavaScript.
     * @return                Whether the action was valid.
     */
    @Override
    public boolean execute(String action, JSONArray args, CallbackContext callbackContext) {
        if (!SCAN.equals(action)) {
            // note: "encode" is not supported on Android
            return false;
        }

        this.callbackContext = callbackContext;
        this.requestArgs = args;

        if (hasPermission()) {
            scan(args);
        } else {
            cordova.requestPermissions(this, PERMISSION_REQUEST_SCAN, PERMISSIONS);
        }
        return true;
    }

    /**
     * Starts the scanning activity.
     */
    public void scan(final JSONArray args) {
        Intent intent = new Intent(cordova.getActivity(), ScanActivity.class);

        JSONObject obj = args != null ? args.optJSONObject(0) : null;
        if (obj != null) {
            intent.putExtra(ScanActivity.EXTRA_PREFER_FRONT_CAMERA, obj.optBoolean(PREFER_FRONTCAMERA, false));
            intent.putExtra(ScanActivity.EXTRA_SHOW_FLIP_CAMERA_BUTTON, obj.optBoolean(SHOW_FLIP_CAMERA_BUTTON, false));
            intent.putExtra(ScanActivity.EXTRA_SHOW_TORCH_BUTTON, obj.optBoolean(SHOW_TORCH_BUTTON, false));
            intent.putExtra(ScanActivity.EXTRA_TORCH_ON, obj.optBoolean(TORCH_ON, false));
            intent.putExtra(ScanActivity.EXTRA_BEEP_ON_SCAN, !obj.optBoolean(DISABLE_BEEP, false));
            if (obj.has(FORMATS)) {
                intent.putExtra(ScanActivity.EXTRA_FORMATS, obj.optString(FORMATS));
            }
            if (obj.has(PROMPT)) {
                intent.putExtra(ScanActivity.EXTRA_PROMPT, obj.optString(PROMPT));
            }
            if (obj.has(ORIENTATION)) {
                intent.putExtra(ScanActivity.EXTRA_ORIENTATION, obj.optString(ORIENTATION));
            }
        }

        cordova.startActivityForResult(this, intent, REQUEST_CODE);
    }

    /**
     * Called when the scanning activity completes.
     */
    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent intent) {
        if (requestCode != REQUEST_CODE || this.callbackContext == null) return;

        if (resultCode == Activity.RESULT_OK && intent != null) {
            this.callbackContext.success(buildResult(
                    intent.getStringExtra(ScanActivity.RESULT_TEXT),
                    intent.getStringExtra(ScanActivity.RESULT_FORMAT),
                    false));
        } else if (resultCode == Activity.RESULT_CANCELED) {
            this.callbackContext.success(buildResult("", "", true));
        } else {
            String message = intent != null ? intent.getStringExtra(ScanActivity.RESULT_ERROR) : null;
            this.callbackContext.error(message != null ? message : "Unexpected error");
        }
        this.callbackContext = null;
    }

    private static JSONObject buildResult(String text, String format, boolean cancelled) {
        JSONObject obj = new JSONObject();
        try {
            obj.put(TEXT, text);
            obj.put(FORMAT, format);
            obj.put(CANCELLED, cancelled);
        } catch (JSONException e) {
            Log.d(LOG_TAG, "This should never happen");
        }
        return obj;
    }

    private boolean hasPermission() {
        for (String p : PERMISSIONS) {
            if (!cordova.hasPermission(p)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Handle permission result (Cordova style)
     */
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) throws JSONException {
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_DENIED) {
                Log.d(LOG_TAG, "Permission Denied!");
                if (callbackContext != null) {
                    callbackContext.sendPluginResult(new PluginResult(PluginResult.Status.ILLEGAL_ACCESS_EXCEPTION));
                    callbackContext = null;
                }
                return;
            }
        }
        if (requestCode == PERMISSION_REQUEST_SCAN) {
            scan(this.requestArgs);
        }
    }

    /**
     * The scanner is a separate Activity, so restore the callback in case the
     * Cordova Activity was killed by the OS while it was in the background.
     */
    @Override
    public void onRestoreStateForActivityResult(Bundle state, CallbackContext callbackContext) {
        this.callbackContext = callbackContext;
    }
}
